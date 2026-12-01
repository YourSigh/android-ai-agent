package dev.agent.runtime
import org.junit.Assert.*
import org.junit.Test
class InputReplyCaptureLeasesTest {
  @Test fun oldFinallyCannotExposeNewCapture() {
    val leases=InputReplyCaptureLeases()
    val old=leases.acquire();val fresh=leases.acquire()
    assertTrue(leases.active)
    leases.release(old);assertTrue(leases.active)
    leases.release(old);assertTrue(leases.active)
    leases.release(fresh);assertFalse(leases.active)
    val last=leases.acquire();leases.release(fresh);assertTrue(leases.active)
    leases.release(last);assertFalse(leases.active)
  }
}
