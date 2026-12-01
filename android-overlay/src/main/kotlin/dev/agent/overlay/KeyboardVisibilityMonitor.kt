package dev.agent.overlay

import android.content.Context
import android.view.WindowInsets
import android.view.WindowManager
import kotlinx.coroutines.*

/** Accessibility overlays do not reliably receive another app's IME animation callbacks.
 * Check only system IME visibility while the input helper is eligible; never scan nodes/pixels.
 * The global insets become hidden before the animating accessibility window disappears.
 */
internal class KeyboardVisibilityMonitor(context: Context, private val closing: () -> Unit) {
  private val wm = context.getSystemService(WindowManager::class.java)
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
  private var job: Job? = null
  fun update(active: Boolean) {
    if (!active) { job?.cancel(); job = null; return }
    if (job?.isActive == true) return
    job = scope.launch {
      var sawVisible = false
      while (isActive) {
        val visible = withContext(Dispatchers.Default) {
          runCatching { wm.currentWindowMetrics.windowInsets.isVisible(WindowInsets.Type.ime()) }.getOrNull()
        }
        if (visible == true) sawVisible = true
        else if (visible == false && sawVisible) { closing(); break }
        delay(32)
      }
    }
  }
  fun destroy() = update(false)
}
