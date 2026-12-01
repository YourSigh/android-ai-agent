package dev.agent.runtime

import dev.agent.perception.Bounds

/** Screen-coordinate conversation rectangle. Excludes composer, keyboard and system status area. */
object InputReplyCaptureBounds {
  fun conversation(app: Bounds, input: Bounds, topInset: Int, keyboards: List<Bounds>, blockers: List<Bounds>): Bounds? {
    if (app.width <= 0 || app.height <= 0 || input.left < app.left || input.right > app.right ||
      input.top < app.top || input.bottom > app.bottom) return null
    val bottom = minOf(input.top, keyboards.filter { it.left < app.right && it.right > app.left && it.bottom > app.top }
      .minOfOrNull { it.top } ?: app.bottom)
    val crop = Bounds(app.left, maxOf(app.top, topInset), app.right, bottom)
    if (crop.width < 48 || crop.height < 80 || blockers.any { intersects(crop, it) }) return null
    return crop
  }
  fun intersects(a: Bounds, b: Bounds) = a.left < b.right && a.right > b.left && a.top < b.bottom && a.bottom > b.top
}
