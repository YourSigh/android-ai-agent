package dev.agent.runtime

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.util.AtomicFile
import java.io.File
import java.io.IOException
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import dev.agent.providers.ProviderConfig
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import java.security.KeyStore

data class RuntimeOptions(val cloudAllowed: Boolean = false, val screenshots: Boolean = false,
  val debugBounds: Boolean = false, val edgeEntry: Boolean = false, val blockedPackages: Set<String> = DEFAULT_BLOCKED) {
  companion object {
    val DEFAULT_BLOCKED = setOf("com.eg.android.AlipayGphone", "com.unionpay", "com.android.settings")
  }
}
/** API key is AES-GCM encrypted with an app-private Android Keystore key. */
class RuntimeSettings(context: Context) {
  private val appContext = context.applicationContext
  private val iconTarget = File(appContext.filesDir, "floating-icon.png")
  /** App-private normalized copy; no persistent picker permission or external URI is retained. */
  val floatingIconFile: File?
    get() = synchronized(iconLock) { iconTarget.takeIf { it.isFile } }

  /** Call on IO. Validate and decode before replacing the previous icon atomically. */
  fun setFloatingIcon(uri: Uri) {
    require(uri.scheme == "content" || uri.scheme == "file") { "请选择本地图片" }
    val input = File.createTempFile("floating-icon-", ".source", appContext.cacheDir)
    var bitmap: Bitmap? = null
    try {
      appContext.contentResolver.openInputStream(uri)?.use { source ->
        input.outputStream().use { target ->
          val buffer = ByteArray(8192)
          var total = 0L
          while (true) {
            val count = source.read(buffer)
            if (count < 0) break
            total += count
            require(total <= 20L * 1024 * 1024) { "图片不能超过 20 MB" }
            target.write(buffer, 0, count)
          }
        }
      } ?: throw IOException("无法读取图片")
      val decoded = ImageDecoder.decodeBitmap(ImageDecoder.createSource(input)) { decoder, info, _ ->
        val width = info.size.width
        val height = info.size.height
        require(width > 0 && height > 0 && width <= 32768 && height <= 32768 &&
          width.toLong() * height <= 100_000_000L) { "图片尺寸过大或无效" }
        val ratio = minOf(1.0, 512.0 / maxOf(width, height))
        decoder.setTargetSize(maxOf(1, (width * ratio).toInt()), maxOf(1, (height * ratio).toInt()))
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
      }
      bitmap = decoded
      synchronized(iconLock) {
        val atomic = AtomicFile(iconTarget)
        val output = atomic.startWrite()
        try {
          check(decoded.compress(Bitmap.CompressFormat.PNG, 100, output)) { "图片保存失败" }
          atomic.finishWrite(output)
        } catch (error: Throwable) {
          atomic.failWrite(output)
          throw error
        }
      }
    } finally {
      bitmap?.recycle()
      input.delete()
    }
  }

  /** Call on IO. Restoring the default does not affect other settings. */
  fun clearFloatingIcon() = synchronized(iconLock) {
    AtomicFile(iconTarget).delete()
    check(!iconTarget.exists()) { "恢复默认图标失败" }
  }

  /** Only this app's bounded, normalized PNG is decoded here. Call on IO. */
  fun loadFloatingIcon(): Bitmap? = synchronized(iconLock) {
    if (!iconTarget.isFile) null else AtomicFile(iconTarget).openRead().use { BitmapFactory.decodeStream(it) }
  }
  companion object { private val iconLock = Any() }

  private val preferences = context.getSharedPreferences("agent-settings", Context.MODE_PRIVATE)
  private val alias = "android-ai-agent-provider"
  private fun key(): SecretKey {
    val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
    (store.getKey(alias, null) as? SecretKey)?.let { return it }
    return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
      init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
        .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
    }.generateKey()
  }
  fun provider(): ProviderConfig {
    val encrypted = preferences.getString("key", "").orEmpty()
    val secret = if (encrypted.isEmpty()) "" else runCatching {
      val bytes = Base64.decode(encrypted, Base64.NO_WRAP)
      val cipher = Cipher.getInstance("AES/GCM/NoPadding")
      cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes.copyOfRange(0, 12)))
      String(cipher.doFinal(bytes.copyOfRange(12, bytes.size)), Charsets.UTF_8)
    }.getOrDefault("")
    return ProviderConfig(preferences.getString("url", "").orEmpty(), secret,
      preferences.getString("model", "").orEmpty(), preferences.getString("visionModel", "").orEmpty(),
      preferences.getBoolean("visionEnabled", false))
  }
  fun saveProvider(config: ProviderConfig) {
    if (config.baseUrl.isNotBlank()) config.endpoint()
    val encrypted = if (config.apiKey.isEmpty()) "" else {
      val cipher = Cipher.getInstance("AES/GCM/NoPadding"); cipher.init(Cipher.ENCRYPT_MODE, key())
      Base64.encodeToString(cipher.iv + cipher.doFinal(config.apiKey.toByteArray(Charsets.UTF_8)), Base64.NO_WRAP)
    }
    preferences.edit().putString("url", config.baseUrl.trim()).putString("key", encrypted)
      .putString("model", config.model.trim()).putString("visionModel", config.visionModel.trim())
      .putBoolean("visionEnabled", config.visionEnabled).apply()
  }
  fun options() = RuntimeOptions(preferences.getBoolean("cloud", false), preferences.getBoolean("screenshots", false),
    preferences.getBoolean("debug", false), preferences.getBoolean("edge", false),
    preferences.getStringSet("blocked", RuntimeOptions.DEFAULT_BLOCKED)?.toSet().orEmpty())
  fun saveOptions(options: RuntimeOptions) {
    preferences.edit().putBoolean("cloud", options.cloudAllowed).putBoolean("screenshots", options.screenshots)
      .putBoolean("debug", options.debugBounds).putBoolean("edge", options.edgeEntry)
      .putStringSet("blocked", options.blockedPackages).apply()
  }
  var observerEnabled: Boolean
    get() = preferences.getBoolean("observer", false)
    set(value) { preferences.edit().putBoolean("observer", value).apply() }
}
