package dev.agent.core

import dev.agent.perception.*
import org.junit.Assert.*
import org.junit.Test

class PolicyAndVerificationTest {
  private val anchor = InputAnchor("chat", 1, Bounds(0, 0, 10, 10), true, true, "draft", "old")
  @Test fun changedScreenDoesNotProveTextWasInserted() {
    val before = ScreenState(packageName = "chat", focusedInput = anchor)
    val action = AgentAction.SetText(anchor, "reply")
    assertFalse(StateActionVerifier().verify(action, before, before.copy(revision = 10)))
    assertTrue(StateActionVerifier().verify(action, before, before.copy(focusedInput = anchor.copy(text = "reply"))))
    assertFalse(StateActionVerifier().verify(action, before, before.copy(focusedInput = anchor.copy(nodeId = "other", text = "reply"))))
  }
  @Test fun excludedAppCannotBeObservedUploadedOrActedOn() {
    val policy = PolicyStore(blocked = setOf("bank")).forApp("bank")
    assertFalse(policy.observationAllowed); assertFalse(policy.interactionAllowed)
    assertFalse(policy.cloudUploadAllowed); assertFalse(policy.autoSubmitAllowed)
  }
  @Test fun defaultsNeverAllowAutomaticSubmissionOrCloudUpload() {
    val policy = PolicyStore().forApp("chat")
    assertFalse(policy.autoSubmitAllowed); assertFalse(policy.cloudUploadAllowed)
  }
}
