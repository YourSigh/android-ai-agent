package dev.agent.perception

import kotlin.math.abs

/** Connected block regions; frames must use the same sampling dimensions. */
class ScreenDiffDetector(private val blockSize: Int = 8, private val threshold: Int = 18) {
  init { require(blockSize > 0); require(threshold in 0..255) }
  fun compare(previous: ScreenFrame?, current: ScreenFrame): ScreenDiff {
    require(current.width > 0 && current.height > 0)
    require(current.gray.size == current.width * current.height)
    if (previous == null || previous.width != current.width || previous.height != current.height) {
      return ScreenDiff(1f, listOf(RegionOfInterest(Bounds(0, 0, current.width, current.height), 1f)))
    }
    require(previous.gray.size == current.gray.size)
    val cols = (current.width + blockSize - 1) / blockSize
    val rows = (current.height + blockSize - 1) / blockSize
    val changed = BooleanArray(cols * rows)
    val scores = FloatArray(changed.size)
    var changedPixels = 0
    for (by in 0 until rows) for (bx in 0 until cols) {
      var total = 0; var count = 0
      for (y in by * blockSize until minOf((by + 1) * blockSize, current.height)) {
        for (x in bx * blockSize until minOf((bx + 1) * blockSize, current.width)) {
          val i = y * current.width + x
          total += abs((current.gray[i].toInt() and 255) - (previous.gray[i].toInt() and 255)); count++
        }
      }
      val i = by * cols + bx
      scores[i] = total.toFloat() / count / 255f
      changed[i] = total.toFloat() / count > threshold
      if (changed[i]) changedPixels += count
    }
    val visited = BooleanArray(changed.size)
    val regions = mutableListOf<RegionOfInterest>()
    for (start in changed.indices) {
      if (!changed[start] || visited[start]) continue
      val queue = ArrayDeque<Int>(); queue.add(start); visited[start] = true
      var minX = cols; var minY = rows; var maxX = 0; var maxY = 0; var score = 0f; var count = 0
      while (queue.isNotEmpty()) {
        val i = queue.removeFirst(); val x = i % cols; val y = i / cols
        minX = minOf(minX, x); minY = minOf(minY, y); maxX = maxOf(maxX, x); maxY = maxOf(maxY, y)
        score += scores[i]; count++
        for ((nx, ny) in listOf(x - 1 to y, x + 1 to y, x to y - 1, x to y + 1)) {
          if (nx !in 0 until cols || ny !in 0 until rows) continue
          val next = ny * cols + nx
          if (changed[next] && !visited[next]) { visited[next] = true; queue.add(next) }
        }
      }
      regions += RegionOfInterest(Bounds(minX * blockSize, minY * blockSize,
        minOf((maxX + 1) * blockSize, current.width), minOf((maxY + 1) * blockSize, current.height)), score / count)
    }
    return ScreenDiff(changedPixels.toFloat() / current.gray.size, regions)
  }
}
interface OverlayPlacementStrategy {
  fun place(input: Bounds, screen: Bounds, overlayWidth: Int, overlayHeight: Int, margin: Int): Bounds
}
class AboveInputPlacement : OverlayPlacementStrategy {
  override fun place(input: Bounds, screen: Bounds, overlayWidth: Int, overlayHeight: Int, margin: Int): Bounds {
    val w = overlayWidth.coerceAtMost(screen.width)
    val x = input.left.coerceIn(screen.left, (screen.right - w).coerceAtLeast(screen.left))
    val y = (input.top - margin - overlayHeight).coerceIn(screen.top, (screen.bottom - overlayHeight).coerceAtLeast(screen.top))
    return Bounds(x, y, x + w, y + overlayHeight)
  }
}
