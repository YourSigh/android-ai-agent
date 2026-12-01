package dev.agent.perception

import org.junit.Assert.*
import org.junit.Test

class KeyboardVisibilityGateTest {
  private val open = Bounds(0, 600, 400, 1000)
  @Test fun closingFramesDisappearWithoutSlidingDown() {
    val gate = KeyboardVisibilityGate()
    assertEquals(open, gate.update(open))
    assertNull(gate.update(open.copy(top = 630)))
    assertNull(gate.update(open.copy(top = 800)))
    assertNull(gate.update(open.copy(top = 950)))
    assertNull(gate.update(null))
    assertEquals(open, gate.update(open))
  }
  @Test fun smallJitterDoesNotHideKeyboard() {
    val gate = KeyboardVisibilityGate(4)
    gate.update(open)
    assertEquals(open.copy(top = 602), gate.update(open.copy(top = 602)))
  }
  @Test fun interruptedCloseCanReopenBeforeWindowRemoval() {
    val gate = KeyboardVisibilityGate()
    gate.update(open)
    assertNull(gate.update(open.copy(top = 800)))
    assertEquals(open, gate.update(open))
  }
  @Test fun animationHideSignalLatchesUntilNewAppearance() {
    val gate = KeyboardVisibilityGate()
    gate.update(open); gate.hideUntilNextAppearance()
    assertNull(gate.update(open))
    gate.update(null)
    assertEquals(open, gate.update(open))
  }
  @Test fun toolbarResizeRecoversOnlyAfterSettling() {
    val gate = KeyboardVisibilityGate()
    val shorter = open.copy(top = 660)
    assertEquals(open, gate.update(open, 0))
    assertNull(gate.update(shorter, 10))
    assertTrue(gate.needsStableRecheck)
    assertNull(gate.update(shorter, 249))
    assertEquals(shorter, gate.update(shorter, 250))
    assertFalse(gate.needsStableRecheck)
  }
  @Test fun closingAnimationTailDoesNotReappearWhenStationary() {
    val gate = KeyboardVisibilityGate()
    gate.update(open, 0)
    val tail = open.copy(top = 950)
    assertNull(gate.update(tail, 10))
    assertFalse(gate.needsStableRecheck)
    assertNull(gate.update(tail, 500))
    assertNull(gate.update(null, 600))
    assertEquals(open, gate.update(open, 700))
  }
  @Test fun explicitCloseDoesNotRecoverJustBecauseBoundsRemain() {
    val gate = KeyboardVisibilityGate()
    gate.update(open, 0); gate.hideUntilNextAppearance()
    assertFalse(gate.needsStableRecheck)
    assertNull(gate.update(open, 500))
    assertNull(gate.update(open, 1000))
    gate.update(null, 1100)
    assertEquals(open, gate.update(open, 1200))
  }
  @Test fun explicitReopenWithReusedGeometryRestoresStar() {
    val gate = KeyboardVisibilityGate()
    assertEquals(open, gate.update(open, 0))
    gate.hideUntilNextAppearance()
    assertNull(gate.update(open, 32))
    assertTrue(gate.needsVisibilityRecheck)
    gate.confirmSystemVisible()
    assertEquals(open, gate.update(open, 312))
  }
  @Test fun visibilityConfirmationCannotReviveAClosingTail() {
    val gate = KeyboardVisibilityGate()
    gate.update(open, 0)
    gate.hideUntilNextAppearance()
    val tail = open.copy(top = 950)
    assertNull(gate.update(tail, 32))
    assertFalse(gate.needsVisibilityRecheck)
    gate.confirmSystemVisible()
    assertNull(gate.update(tail, 400))
  }
  @Test fun continuingMotionRestartsSettlingWindow() {
    val gate = KeyboardVisibilityGate()
    gate.update(open, 0)
    assertNull(gate.update(open.copy(top = 630), 10))
    val shorter = open.copy(top = 660)
    assertNull(gate.update(shorter, 200))
    assertNull(gate.update(shorter, 300))
    assertEquals(shorter, gate.update(shorter, 440))
  }
}
