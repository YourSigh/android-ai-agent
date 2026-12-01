package dev.agent.runtime
import org.junit.Assert.*
import org.junit.Test
class InputReplyRequestGuardTest {
  @Test fun sameTextButNewTargetCardDiscardsPendingResult() {
    val g=InputReplyRequestGuard();val token=g.begin("chat.fixture",7)
    g.contentChanged("keyboard.fixture",8,true);assertTrue(g.current(token))
    g.contentChanged("chat.fixture",7,false);assertTrue(g.current(token))
    g.contentChanged("chat.fixture",7,true);assertFalse(g.current(token))
    val fresh=g.begin("chat.fixture",7);assertTrue(g.current(fresh));assertFalse(g.current(token))
    g.finish(token);assertTrue(g.current(fresh));g.cancel();assertFalse(g.current(fresh))
  }
}
