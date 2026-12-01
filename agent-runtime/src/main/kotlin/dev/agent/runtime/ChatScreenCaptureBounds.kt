package dev.agent.runtime

import dev.agent.perception.Bounds

/** Legacy display captures may upload only a validated, unobscured app rectangle. */
object ChatScreenCaptureBounds {
  fun crop(app: Bounds, displayWidth: Int, displayHeight: Int, overlaps: List<Bounds>): Bounds? {
    if (displayWidth <= 0 || displayHeight <= 0 || app.left < 0 || app.top < 0 ||
      app.right > displayWidth || app.bottom > displayHeight || app.right <= app.left || app.bottom <= app.top) return null
    if (overlaps.any { it.left < app.right && it.right > app.left && it.top < app.bottom && it.bottom > app.top }) return null
    return app
  }
}
