package dev.agent.providers

import dev.agent.core.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.*
import java.io.IOException
import java.util.Base64
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class ProviderConfig(val baseUrl: String, val apiKey: String, val model: String,
  val visionModel: String = "", val visionEnabled: Boolean = false) {
  val configured get() = baseUrl.isNotBlank() && apiKey.isNotBlank() && model.isNotBlank()
  fun endpoint(): String {
    val url = baseUrl.trim().trimEnd('/')
    require(url.startsWith("https://") && url.toHttpUrlOrNull() != null) { "请填写有效的 HTTPS 模型地址" }
    return if (url.endsWith("/chat/completions")) url else "$url/chat/completions"
  }
}
/** Owns no credentials storage. Cancellation cancels the active HTTP call. */
class OpenAICompatibleProvider(private val config: ProviderConfig) : ModelProvider {
  internal var client = OkHttpClient.Builder().connectTimeout(20, TimeUnit.SECONDS)
    .readTimeout(60, TimeUnit.SECONDS).callTimeout(90, TimeUnit.SECONDS).build()
  override val capabilities = ModelCapabilities(config.visionEnabled && config.visionModel.isNotBlank())
  private fun body(messages: List<Message>, stream: Boolean): JSONObject = JSONObject()
    .put("model", config.model).put("stream", stream).put("messages", JSONArray().apply {
      messages.forEach { put(JSONObject().put("role", it.role).put("content", it.content)) }
    })
  private fun call(body: JSONObject): Call {
    require(config.configured) { "请先配置模型地址、名称和 API Key" }
    require(config.apiKey.none { it.isISOControl() }) { "API Key 包含无效字符" }
    return client.newCall(Request.Builder().url(config.endpoint())
      .header("Authorization", "Bearer ${config.apiKey}")
      .post(body.toString().toRequestBody("application/json".toMediaType())).build())
  }
  private suspend fun await(call: Call): Response = suspendCancellableCoroutine { continuation ->
    continuation.invokeOnCancellation { call.cancel() }
    call.enqueue(object : Callback {
      override fun onFailure(call: Call, e: IOException) {
        if (continuation.isActive) continuation.resumeWithException(IOException("模型网络请求失败，请检查网络与地址"))
      }
      override fun onResponse(call: Call, response: Response) {
        continuation.resume(response) { _, value, _ -> value.close() }
      }
    })
  }
  private fun check(response: Response) { require(response.isSuccessful) { "模型服务返回 HTTP ${response.code}，请检查配置或额度" } }
  private fun content(json: JSONObject, delta: Boolean = false): String {
    val choice = json.optJSONArray("choices")?.optJSONObject(0) ?: return ""
    val value = choice.optJSONObject(if (delta) "delta" else "message")?.opt("content")
    return when (value) {
      is String -> value
      is JSONArray -> (0 until value.length()).joinToString("") { value.optJSONObject(it)?.optString("text").orEmpty() }
      else -> ""
    }
  }
  private fun parseJson(value: String): JSONObject = try { JSONObject(value) }
    catch (_: JSONException) { throw IllegalStateException("模型响应格式不兼容") }
  private suspend fun complete(payload: JSONObject): ModelResponse = withContext(Dispatchers.IO) {
    coroutineScope {
      val active = call(payload)
      val cancellation = launch { try { awaitCancellation() } finally { active.cancel() } }
      try {
        await(active).use { response -> check(response); ModelResponse(content(parseJson(response.body?.string() ?: error("模型响应为空")))) }
      } finally { cancellation.cancel() }
    }
  }
  override suspend fun chat(messages: List<Message>): ModelResponse = complete(body(messages, false))
  override fun stream(messages: List<Message>): Flow<String> = flow {
    val active = call(body(messages, true))
    coroutineScope {
      val cancellation = launch { try { awaitCancellation() } finally { active.cancel() } }
      try {
        await(active).use { response ->
          check(response)
          val reader = response.body?.charStream()?.buffered() ?: error("模型响应为空")
          val data = StringBuilder()
          while (currentCoroutineContext().isActive) {
            val line = reader.readLine() ?: break
            if (line.isBlank()) {
              if (data.isNotEmpty()) {
                val payload = data.toString().trim(); data.clear()
                if (payload == "[DONE]") break
                val json = parseJson(payload)
                require(!json.has("error")) { "模型流式响应失败" }
                val token = content(json, true)
                if (token.isNotEmpty()) emit(token)
              }
            } else if (line.startsWith("data:")) {
              if (data.isNotEmpty()) data.append('\n')
              data.append(line.removePrefix("data:").trimStart())
            }
          }
        }
      } finally { cancellation.cancel() }
    }
  }.flowOn(Dispatchers.IO)
  override suspend fun vision(prompt: String, image: ByteArray): ModelResponse = withContext(Dispatchers.IO) {
    require(capabilities.vision) { "未配置支持图片的视觉模型" }
    require(image.size <= 4 * 1024 * 1024) { "ROI 图片过大" }
    val payload = JSONObject().put("model", config.visionModel).put("stream", false)
      .put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", JSONArray()
        .put(JSONObject().put("type", "text").put("text", prompt))
        .put(JSONObject().put("type", "image_url").put("image_url", JSONObject()
          .put("url", "data:image/jpeg;base64,${Base64.getEncoder().encodeToString(image)}"))))))
    complete(payload)
  }
}
