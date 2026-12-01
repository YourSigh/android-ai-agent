package dev.agent.runtime

import android.content.Context
import java.security.MessageDigest

/** Purpose-separated keys share the existing revoke-all mechanism, never the chat-only grants. */
class InputReplyConsentStore(context: Context) {
  private val prefs = context.getSharedPreferences("chat-screen-consent", Context.MODE_PRIVATE)
  val enabled get() = prefs.getBoolean("ask_or_capture_on_send", true)
  fun granted(key: String) = enabled && key in prefs.getStringSet("grants", emptySet()).orEmpty()
  fun revokeReplyGrants() { prefs.edit().putStringSet("grants", InputReplyConsentKey.withoutReplyGrants(prefs.getStringSet("grants", emptySet()).orEmpty())).apply() }
  fun grant(key: String) { prefs.edit().putStringSet("grants", prefs.getStringSet("grants", emptySet()).orEmpty() + key).apply() }
}
object InputReplyConsentKey {
  fun withoutReplyGrants(grants: Set<String>) = grants.filterNot { it.startsWith("reply:") }.toSet()
  fun of(app: String, endpoint: String, model: String): String {
    require(app.isNotBlank() && endpoint.startsWith("https://") && model.isNotBlank())
    val value = listOf("reply-screenshot-v1", app, endpoint, model).joinToString("") { "${it.length}:$it" }
    return "reply:" + MessageDigest.getInstance("SHA-256").digest(value.toByteArray()).joinToString("") { "%02x".format(it.toInt() and 255) }
  }
}
