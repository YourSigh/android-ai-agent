package dev.agent.action

import android.content.Context
import android.content.Intent
import java.util.Locale

// Only launchable app identities are kept locally. The inventory is never sent to a model.
data class LaunchableApp(val label: String, val packageName: String)
data class AppMatches(val exact: LaunchableApp? = null, val choices: List<LaunchableApp> = emptyList())
class LaunchableAppCatalog(private val context: Context) {
  fun apps(): List<LaunchableApp> = context.packageManager.queryIntentActivities(
    Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
    .filter { it.activityInfo.exported && it.activityInfo.enabled && it.activityInfo.applicationInfo.enabled }
    .map { LaunchableApp(it.loadLabel(context.packageManager).toString(), it.activityInfo.packageName) }
    .distinctBy { it.packageName }.sortedBy { it.label.lowercase(Locale.ROOT) }
  fun find(query: String): AppMatches {
    val all = apps(); val q = normalized(query)
    if (q == "浏览器" || q == "browser") {
      val browser = context.packageManager.resolveActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://example.com")), android.content.pm.PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName
      all.firstOrNull { it.packageName == browser }?.let { return AppMatches(it) }
      return AppMatches(choices = all.filter { it.label.contains("浏览器") || it.packageName in setOf("com.android.chrome", "org.mozilla.firefox", "com.microsoft.emmx") })
    }
    val alias = when (q) {
      "微信", "wechat" -> "com.tencent.mm"
      "qq" -> "com.tencent.mobileqq"
      "设置", "系统设置", "settings" -> "com.android.settings"
      "chrome", "谷歌浏览器" -> "com.android.chrome"
      "相册", "照片", "photos" -> "com.google.android.apps.photos"
      else -> null
    }
    val exact = all.filter { normalized(it.label) == q || it.packageName.equals(query, ignoreCase = true) }
    if (exact.size == 1) return AppMatches(exact.single())
    if (exact.size > 1) return AppMatches(choices = exact)
    all.firstOrNull { it.packageName == alias }?.let { return AppMatches(it) }
    return AppMatches(choices = all.filter { normalized(it.label).contains(q) || it.packageName.contains(query, ignoreCase = true) }.take(8))
  }
  private fun normalized(text: String) = text.lowercase(Locale.ROOT).replace(Regex("[\\s_-]"), "")
}
