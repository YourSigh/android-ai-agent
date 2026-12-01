package dev.agent.perception

import org.junit.Assert.*
import org.junit.Test

class ScreenDiffDetectorTest {
  private fun frame(bytes: ByteArray) = ScreenFrame(32, 32, bytes, 0)
  @Test fun unchangedFramesProduceNoRegions() {
    val data = ByteArray(1024) { 40 }
    val diff = ScreenDiffDetector().compare(frame(data), frame(data.copyOf()))
    assertEquals(0f, diff.changedRatio, 0f); assertTrue(diff.regions.isEmpty())
  }
  @Test fun adjacentBlocksMergeAndDistantBlocksRemainSeparate() {
    val after = ByteArray(1024)
    for (y in 0 until 8) for (x in 0 until 16) after[y * 32 + x] = 255.toByte()
    for (y in 24 until 32) for (x in 24 until 32) after[y * 32 + x] = 255.toByte()
    val diff = ScreenDiffDetector().compare(frame(ByteArray(1024)), frame(after))
    assertEquals(0.1875f, diff.changedRatio, 0f)
    assertEquals(listOf(Bounds(0, 0, 16, 8), Bounds(24, 24, 32, 32)), diff.regions.map { it.bounds })
  }
  @Test fun resizedFrameEstablishesNewBaseline() {
    val diff = ScreenDiffDetector().compare(frame(ByteArray(1024)), ScreenFrame(10, 10, ByteArray(100), 1))
    assertEquals(1f, diff.changedRatio, 0f); assertEquals(Bounds(0, 0, 10, 10), diff.regions.single().bounds)
  }
  @Test fun placementStaysWithinDisplay() {
    val placement = AboveInputPlacement()
    assertEquals(Bounds(60, 492, 400, 608), placement.place(Bounds(350, 616, 400, 700), Bounds(0, 24, 400, 800), 340, 116, 8))
  }
}
