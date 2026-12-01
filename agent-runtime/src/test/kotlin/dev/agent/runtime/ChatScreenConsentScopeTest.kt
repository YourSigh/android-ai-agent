package dev.agent.runtime

import org.junit.Assert.*
import org.junit.Test

class ChatScreenConsentScopeTest {
  private val original = ChatScreenConsentScope("example.chat", "https://model.example/v1/chat/completions", "text-model", "vision-model")
  @Test fun defaultEmptyGrantsNeverCapture() {
    assertFalse(original.mayCapture(emptySet(), true, true, true, true, true))
  }
  @Test fun acceptedExactScopeWorksWithoutPerMessageSwitch() {
    val grants = setOf(original.key())
    assertTrue(original.mayCapture(grants, true, true, true, true, true))
    assertTrue(original.mayCapture(grants, true, true, true, true, true))
  }
  @Test fun differentAppEndpointOrEitherModelRequiresNewConsent() {
    val grants = setOf(original.key())
    listOf(original.copy(packageName = "other.chat"), original.copy(endpoint = "https://other.example/v1/chat/completions"),
      original.copy(model = "new-text"), original.copy(visionModel = "new-vision")).forEach {
      assertFalse(it.mayCapture(grants, true, true, true, true, true))
    }
  }
  @Test fun disableRevokeBlockedStoppedOrPrivacyOffPreventCapture() {
    val grants = setOf(original.key())
    assertFalse(original.mayCapture(grants, false, true, true, true, true))
    assertFalse(original.mayCapture(grants, true, false, true, true, true))
    assertFalse(original.mayCapture(grants, true, true, false, true, true))
    assertFalse(original.mayCapture(grants, true, true, true, false, true))
    assertFalse(original.mayCapture(grants, true, true, true, true, false))
    assertFalse(original.mayCapture(emptySet(), true, true, true, true, true))
  }
  @Test fun hashedKeysDoNotStoreDestinationAndFieldsCannotSpoofEachOther() {
    assertEquals(64, original.key().length)
    assertFalse(original.key().contains("example"))
    assertNotEquals(original.copy(packageName = "a:b", endpoint = "c").key(),
      original.copy(packageName = "a", endpoint = "b:c").key())
  }
}
