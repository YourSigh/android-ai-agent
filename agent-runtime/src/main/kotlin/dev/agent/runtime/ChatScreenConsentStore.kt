package dev.agent.runtime

import android.content.Context

/** Empty by default: automatic-on-send needs first-use, app/provider-scoped permission. */
class ChatScreenConsentStore(context: Context) {
  private val prefs = context.getSharedPreferences("chat-screen-consent", Context.MODE_PRIVATE)
  // This permits asking, not capturing. Capture additionally requires an exact grant.
  var enabled: Boolean
    get() = prefs.getBoolean("ask_or_capture_on_send", true)
    set(value) { prefs.edit().putBoolean("ask_or_capture_on_send", value).apply() }
  fun grants(): Set<String> = prefs.getStringSet("grants", emptySet())?.toSet().orEmpty()
  fun prefersText(scope: ChatScreenConsentScope) = scope.key() in prefs.getStringSet("text_only", emptySet()).orEmpty()
  fun preferText(scope: ChatScreenConsentScope) {
    prefs.edit().putStringSet("text_only", prefs.getStringSet("text_only", emptySet()).orEmpty() + scope.key())
      .putStringSet("grants", grants() - scope.key()).apply()
  }
  fun grant(scope: ChatScreenConsentScope) {
    prefs.edit().putStringSet("grants", grants() + scope.key())
      .putStringSet("text_only", prefs.getStringSet("text_only", emptySet()).orEmpty() - scope.key()).apply()
  }
  fun revokeAll() { prefs.edit().remove("grants").remove("text_only").apply() }
}
