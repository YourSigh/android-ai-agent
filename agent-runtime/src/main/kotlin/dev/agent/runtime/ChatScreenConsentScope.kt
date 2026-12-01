package dev.agent.runtime

import java.security.MessageDigest

/** Consent is for one app and an exact provider/model combination, never all apps. */
data class ChatScreenConsentScope(val packageName: String, val endpoint: String, val model: String, val visionModel: String) {
  fun key(): String {
    require(packageName.isNotBlank() && endpoint.isNotBlank() && model.isNotBlank() && visionModel.isNotBlank())
    // Length-prefixed fields avoid delimiter collisions; no API keys are stored.
    val value = listOf(packageName, endpoint, model, visionModel).joinToString("") { "${it.length}:$it" }
    return MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
      .joinToString("") { "%02x".format(it.toInt() and 255) }
  }
  fun mayCapture(grants: Set<String>, autoEnabled: Boolean, cloudAllowed: Boolean, visionEnabled: Boolean,
    observerEnabled: Boolean, packageAllowed: Boolean): Boolean =
    autoEnabled && cloudAllowed && visionEnabled && observerEnabled && packageAllowed && key() in grants
}
