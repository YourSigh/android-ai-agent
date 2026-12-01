package dev.agent.perception

/** Hide during shrinking/downward IME animation. A substantial, settled keyboard can resize in place. */
class KeyboardVisibilityGate(private val jitterPx: Int = 4) {
  private var previous: Bounds? = null
  private var closing = false
  private var explicitlyHidden = false
  private var openHeight = 0
  private var stableSince = 0L
  /** Caller may re-sample actual IME windows after 300ms; never synthesize visibility. */
  val needsStableRecheck: Boolean
    get() = closing && !explicitlyHidden && hasSubstantialWindow
  val needsVisibilityRecheck: Boolean
    get() = explicitlyHidden && hasSubstantialWindow

  private val hasSubstantialWindow: Boolean
    get() = (previous?.height ?: 0) >= maxOf(jitterPx * 8, openHeight / 2)

  /** Insets can report a fresh IME even if Android reused the window and the same coordinates. */
  fun confirmSystemVisible() {
    if (needsVisibilityRecheck) { explicitlyHidden = false; closing = false }
  }

  fun hideUntilNextAppearance() { closing = true; explicitlyHidden = true }
  fun update(bounds: Bounds?, nowMs: Long = System.nanoTime() / 1_000_000): Bounds? {
    if (bounds == null) {
      previous = null; closing = false; explicitlyHidden = false; openHeight = 0; stableSince = nowMs
      return null
    }
    val old = previous
    if (old == null) { stableSince = nowMs; openHeight = bounds.height }
    else {
      val moved = kotlin.math.abs(bounds.top - old.top) > jitterPx ||
        kotlin.math.abs(bounds.bottom - old.bottom) > jitterPx ||
        kotlin.math.abs(bounds.left - old.left) > jitterPx || kotlin.math.abs(bounds.right - old.right) > jitterPx
      if (moved) stableSince = nowMs
      if (bounds.top > old.top + jitterPx && bounds.height < old.height - jitterPx) closing = true
      if (closing && bounds.top < old.top - jitterPx && bounds.height > old.height + jitterPx) {
        closing = false; explicitlyHidden = false; openHeight = bounds.height
      }
      // Toolbar/layout changes can shrink an IME without dismissing it. Do not revive short
      // closing-animation tails or override an explicit system-visibility close signal.
      if (closing && !explicitlyHidden && !moved && nowMs - stableSince >= 240 &&
        bounds.height >= maxOf(jitterPx * 8, openHeight / 2)) {
        closing = false; openHeight = bounds.height
      }
    }
    previous = bounds
    if (!closing) openHeight = bounds.height
    return if (closing) null else bounds
  }
}
