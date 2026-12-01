package dev.agent.runtime

/** A content/scroll event invalidates a pending visual reply even if accessibility text stays equal. */
class InputReplyRequestGuard {
  private var epoch = 0L
  private var target: Pair<String, Int>? = null
  @Synchronized fun begin(app: String, window: Int): Long { target = app to window; return ++epoch }
  @Synchronized fun contentChanged(app: String?, window: Int, applicationContentEvent: Boolean) {
    if (applicationContentEvent && target == (app to window)) epoch++
  }
  @Synchronized fun current(token: Long) = target != null && token == epoch
  @Synchronized fun finish(token: Long) { if (token == epoch) target = null }
  @Synchronized fun cancel() { target = null; epoch++ }
}
