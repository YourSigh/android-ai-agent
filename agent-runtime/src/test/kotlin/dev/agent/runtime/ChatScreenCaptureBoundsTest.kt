package dev.agent.runtime

import dev.agent.perception.Bounds
import org.junit.Assert.*
import org.junit.Test

class ChatScreenCaptureBoundsTest {
  private val app = Bounds(20, 50, 380, 850)
  @Test fun cropsExactlyToAuthorizedAppNotFullDisplay() {
    assertEquals(app, ChatScreenCaptureBounds.crop(app, 400, 900, emptyList()))
  }
  @Test fun rejectsOutOfDisplayEmptyOrRotatedDimensions() {
    for (bounds in listOf(Bounds(-1, 0, 380, 850), Bounds(0, 0, 401, 900), Bounds(20, 50, 20, 850)))
      assertNull(ChatScreenCaptureBounds.crop(bounds, 400, 900, emptyList()))
    assertNull(ChatScreenCaptureBounds.crop(app, 900, 400, emptyList()))
  }
  @Test fun rejectsImeAndOtherAppsOverlappingButNotAdjacentSplitScreen() {
    assertNull(ChatScreenCaptureBounds.crop(app, 400, 900, listOf(Bounds(0, 600, 400, 900))))
    assertNull(ChatScreenCaptureBounds.crop(app, 400, 900, listOf(Bounds(100, 100, 200, 200))))
    assertEquals(app, ChatScreenCaptureBounds.crop(app, 400, 900, listOf(Bounds(380, 50, 400, 850))))
  }
}
