package dev.agent.overlay

import android.content.Context
import android.content.ClipData
import android.content.ClipboardManager
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.view.*
import android.widget.Toast
import android.os.SystemClock
import androidx.compose.runtime.*
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.*
import androidx.savedstate.*
import dev.agent.perception.*

private class WindowOwner : LifecycleOwner, SavedStateRegistryOwner {
  private val registry = LifecycleRegistry(this)
  private val saved = SavedStateRegistryController.create(this)
  override val lifecycle: Lifecycle get() = registry
  override val savedStateRegistry get() = saved.savedStateRegistry
  init { saved.performAttach(); saved.performRestore(null); registry.currentState = Lifecycle.State.RESUMED }
  fun destroy() { registry.currentState = Lifecycle.State.DESTROYED }
}

/** Window coordinates are physical pixels; card sizes are dp. */
class FloatingAssistant(private val context: Context,
  private val onGenerate: () -> Unit, private val onFill: () -> Unit,
  private val onChat: (String) -> Unit, private val onCancel: () -> Unit,
  private val onVision: () -> Unit, private val onCancelSuggestion: () -> Unit = {},
  private val onOpenApp: (String) -> Unit = {}, private val onImeClosing: () -> Unit = {}) {
  private val wm = context.getSystemService(WindowManager::class.java)
  private val preferences = context.getSharedPreferences("assistant_ui", Context.MODE_PRIVATE)
  private val owners = mutableMapOf<View, WindowOwner>()
  private val entry = FloatingEntry(context, ::togglePanel)
  private val imeMonitor = KeyboardVisibilityMonitor(context, onImeClosing)
  private var bar: ComposeView? = null
  private var panel: ComposeView? = null
  private var anchor: InputAnchor? = null
  private var hidden = false
  private var keyboardBounds: Bounds? = null
  private var introRead by mutableStateOf(preferences.getBoolean("keyboard_intro_read", false))
  private var expanded by mutableStateOf(false)
  private var introVisible by mutableStateOf(false)
  private var suggestion by mutableStateOf("")
  private var message by mutableStateOf("点击星星，生成回复建议")
  private var busy by mutableStateOf(false)
  private var reply by mutableStateOf("")
  private var question by mutableStateOf("")
  private var draft by mutableStateOf("")
  private var chatBusy by mutableStateOf(false)
  private var appChoices by mutableStateOf(emptyList<AppChoice>())
  private var keyboardSignalAt = 0L
  private var firstFramePending = false
  private var appearanceCount = 0L
  private var drawnAppearance = 0L
  private var shownLatency = -1L
  private var hiddenLatency = -1L
  private var layoutUpdates = 0L
  private var restingX = 0
  private var restingY = 0

  private var preferredWidth = preferences.getInt("panel_width_dp", 304)
  private var preferredHeight = preferences.getInt("panel_height_dp", 390)
  private var resizeSession: PanelResize? = null
  private data class PanelResize(val width: Int, val height: Int, var dx: Float = 0f, var dy: Float = 0f)

  fun setFloatingIcon(bitmap: Bitmap?) = entry.icon(bitmap)
  fun setEntryMode(edge: Boolean) { warmSuggestion(); entry.mode(edge); entry.hide(hidden || panel != null) }
  fun showEntry() { warmSuggestion(); entry.show(); entry.hide(hidden || panel != null) }
  fun updateAnchor(value: InputAnchor?) {
    if (anchor?.contextKey != value?.contextKey) {
      suggestion = ""; busy = false; expanded = false; message = "点击星星，生成回复建议"
    }
    anchor = value; syncSuggestion()
  }
  private fun acknowledgeIntro() {
    introRead = true; preferences.edit().putBoolean("keyboard_intro_read", true).apply(); syncSuggestion()
  }
  private fun generate() { acknowledgeIntro(); expanded = true; syncSuggestion(); onGenerate() }
  private fun collapseSuggestion() {
    onCancelSuggestion(); suggestion = ""; busy = false; expanded = false; syncSuggestion()
  }
  private fun syncSuggestion() {
    val input = anchor
    val keyboard = keyboardBounds?.takeIf { it.height > dp(32) }
    imeMonitor.update(input != null && keyboard != null && panel == null && !hidden)
    if (input == null || keyboard == null || panel != null) { removeBar(); return }
    val s = screen()
    val keyboardTop = minOf(keyboard.top - dp(6), s.bottom)
    val displayed = suggestion.ifBlank { if (busy) "正在结合上下文生成…" else message }
    val fontScale = context.resources.configuration.fontScale
    val widthDp = s.width / context.resources.displayMetrics.density - 16
    val charsPerLine = ((widthDp - 130).coerceAtLeast(60f) / (12 * fontScale)).coerceAtLeast(4f)
    val lines = displayed.lines().sumOf { maxOf(1, kotlin.math.ceil(it.length / charsPerLine).toInt()) }
    val replyHeight = (16 + lines * 16 * fontScale).toInt().coerceIn(44, 112)
    introVisible = !introRead && !expanded && keyboardTop - dp(144) >= s.top
    var width = if (expanded) s.width - dp(16) else minOf(dp(if (introVisible) 260 else 40), s.width - dp(24))
    var height = dp(if (expanded) replyHeight else if (introVisible) 144 else 40)
    var x = if (expanded) s.left + dp(8) else (keyboard.left + dp(12)).coerceIn(s.left + dp(12), (s.right - width - dp(12)).coerceAtLeast(s.left + dp(12)))
    fun safeBottom(): Int = if (input.bounds.left < x + width && input.bounds.right > x &&
      input.bounds.top < keyboardTop && input.bounds.bottom > keyboardTop - height) minOf(keyboardTop, input.bounds.top - dp(6)) else keyboardTop
    var bottom = safeBottom()
    // A guide must never hide the star on a cramped screen, or cover the active field.
    if (introVisible && bottom - height < s.top) {
      introVisible = false; width = dp(40); height = dp(40)
      x = (keyboard.left + dp(12)).coerceIn(s.left + dp(12), (s.right - width - dp(12)).coerceAtLeast(s.left + dp(12)))
      bottom = safeBottom()
    }
    if (bottom - height < s.top) { removeBar(); return }
    warmSuggestion()
    val v = bar ?: return
    val p = v.layoutParams as WindowManager.LayoutParams
    val changed = p.width != width || p.height != height || p.x != x || p.y != bottom - height || p.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE != 0
    if (changed) {
      p.width = width; p.height = height; p.x = x; p.y = bottom - height
      p.flags = p.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
      wm.updateViewLayout(v, p); layoutUpdates++
    }
    v.visibility = if (hidden) View.INVISIBLE else View.VISIBLE
  }
  /** Keep one pre-composed window alive across IME sessions instead of rebuilding it. */
  private fun warmSuggestion() {
    if (bar != null) return
    bar = compose {
      InputCompanion(suggestion, message, busy, expanded, introVisible,
        ::generate, onFill, ::collapseSuggestion, ::acknowledgeIntro)
    }.also { view ->
      view.visibility = View.INVISIBLE
      val p = params(dp(40), dp(40), false).apply { flags = flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE }
      wm.addView(view, p)
      view.viewTreeObserver.addOnPreDrawListener {
        if (firstFramePending && view.visibility == View.VISIBLE) {
          shownLatency = SystemClock.elapsedRealtime() - keyboardSignalAt; drawnAppearance = appearanceCount; firstFramePending = false
        }; true
      }
    }
  }
  fun performance() = InputOverlayPerformance(shownLatency, hiddenLatency, layoutUpdates, appearanceCount, drawnAppearance)
  fun updateAppChoices(choices: List<AppChoice>) { appChoices = choices }
  fun updateSuggestion(text: String, status: String, loading: Boolean) {
    if (text.isNotEmpty() || loading) expanded = true
    else if (suggestion.isNotEmpty()) expanded = false // Stale/filled content returns to the star.
    suggestion = text; message = status; busy = loading; syncSuggestion()
  }
  fun updateChat(text: String, loading: Boolean) { reply = text; chatBusy = loading }
  fun stopChatLoading() { chatBusy = false }
  fun hideChatKeyboard() {
    val view = panel ?: return
    context.getSystemService(android.view.inputmethod.InputMethodManager::class.java)
      .hideSoftInputFromWindow(view.windowToken, 0)
    view.clearFocus()
  }
  fun isPanelOpen() = panel != null
  fun updateKeyboard(bounds: Bounds?) {
    val now = SystemClock.elapsedRealtime()
    if (keyboardBounds == null && bounds != null) { keyboardSignalAt = now; appearanceCount++; firstFramePending = true }
    val closed = keyboardBounds != null && bounds == null
    keyboardBounds = bounds
    if (closed) { removeBar(); firstFramePending = false; hiddenLatency = SystemClock.elapsedRealtime() - now }
    if (closed && panel == null) { onCancelSuggestion(); expanded = false; suggestion = ""; busy = false }
    layoutPanel(); syncSuggestion()
  }
  private fun panelBottom(s: Bounds): Int = minOf(s.bottom,
    keyboardBounds?.takeIf { it.height > dp(32) && (it.width > s.width * .65f || it.bottom >= s.bottom - dp(100)) }?.top ?: s.bottom)
  private fun panelSize(s: Bounds, bottom: Int = panelBottom(s)): Pair<Int, Int> =
    dp(preferredWidth).coerceIn(1, (s.width - dp(24)).coerceAtLeast(1)) to
      dp(preferredHeight).coerceIn(1, (bottom - s.top - dp(16)).coerceAtLeast(1))

  private fun layoutPanel() {
    val v = panel ?: return
    val s = screen(); val bottom = panelBottom(s); val (width, height) = panelSize(s, bottom)
    val p = v.layoutParams as WindowManager.LayoutParams
    val x = restingX.coerceIn(s.left + dp(12), (s.right - width - dp(12)).coerceAtLeast(s.left + dp(12)))
    val y = restingY.coerceIn(s.top + dp(8), (bottom - height - dp(8)).coerceAtLeast(s.top + dp(8)))
    if (p.width != width || p.height != height || p.x != x || p.y != y) {
      p.width = width; p.height = height; p.x = x; p.y = y
      wm.updateViewLayout(v, p)
    }
  }
  private fun dragPanel(dx: Float, dy: Float) {
    val v = panel ?: return
    val p = v.layoutParams as WindowManager.LayoutParams
    restingX = p.x + dx.toInt(); restingY = p.y + dy.toInt(); layoutPanel()
    restingX = p.x; restingY = p.y
  }
  private fun startResize() {
    val p = panel?.layoutParams as? WindowManager.LayoutParams ?: return
    restingX = p.x; restingY = p.y
    resizeSession = PanelResize(p.width, p.height)
  }
  private fun resizePanel(dx: Float, dy: Float) {
    val state = resizeSession ?: return
    val s = screen()
    val maxW = (s.right - restingX - dp(12)).coerceAtLeast(1)
    val maxH = (panelBottom(s) - restingY - dp(8)).coerceAtLeast(1)
    val minW = minOf(dp(240), state.width, maxW)
    val minH = minOf(dp(228), state.height, maxH)
    val density = context.resources.displayMetrics.density
    state.dx += dx; state.dy += dy
    if (state.dx != 0f) {
      val target = (state.width + state.dx).toInt().coerceIn(minW, maxW)
      preferredWidth = (target / density).toInt().coerceAtLeast(1)
    }
    if (state.dy != 0f) {
      val target = (state.height + state.dy).toInt().coerceIn(minH, maxH)
      // If the IME forces a smaller panel, avoid saving a temporary keyboard-constrained height as the preference.
      if (maxH >= dp(228)) preferredHeight = (target / density).toInt().coerceAtLeast(1)
    }
    layoutPanel()
  }
  private fun finishResize() { resizeSession = null; savePanelPosition() }
  private fun savePanelPosition() {
    val s = screen(); val (w, h) = panelSize(s, s.bottom)
    val minX = s.left + dp(12); val minY = s.top + dp(8)
    preferences.edit().putInt("panel_width_dp", preferredWidth).putInt("panel_height_dp", preferredHeight)
      .putFloat("panel_x_v2", ((restingX - minX).toFloat() / (s.width - w - dp(24)).coerceAtLeast(1)).coerceIn(0f, 1f))
      .putFloat("panel_y_v2", ((restingY - minY).toFloat() / (s.height - h - dp(16)).coerceAtLeast(1)).coerceIn(0f, 1f)).apply()
  }
  fun setCaptureHidden(value: Boolean) {
    hidden = value; entry.hide(value || panel != null)
    panel?.visibility = if (value) View.INVISIBLE else View.VISIBLE
    if (value) removeBar() else syncSuggestion()
  }
  fun dismissPanel() = dismissPanel(cancelWork = true)
  fun dismissPanel(cancelWork: Boolean) {
    panel?.let { finishResize(); remove(it) }; panel = null
    if (cancelWork) onCancel()
    entry.hide(hidden); syncSuggestion()
  }
  fun showPanel() { if (panel == null) togglePanel() }
  private fun togglePanel() {
    if (panel != null) { dismissPanel(); return }
    onCancelSuggestion(); expanded = false; suggestion = ""; busy = false
    removeBar(); entry.hide(true)
    val s = screen()
    val (fullWidth, fullHeight) = panelSize(s, s.bottom)
    restingX = s.left + if (preferences.contains("panel_x_v2"))
      dp(12) + ((s.width - fullWidth - dp(24)).coerceAtLeast(0) * preferences.getFloat("panel_x_v2", .5f)).toInt()
      else ((s.width - fullWidth) * preferences.getFloat("panel_x", .5f)).toInt()
    restingY = s.top + if (preferences.contains("panel_y_v2"))
      dp(8) + ((s.height - fullHeight - dp(16)).coerceAtLeast(0) * preferences.getFloat("panel_y_v2", .32f)).toInt()
      else ((s.height - fullHeight) * preferences.getFloat("panel_y", .32f)).toInt()
    panel = compose {
      AssistantChatCard(reply, question, draft, chatBusy, { draft = it }, {
        val text = draft.trim()
        if (text.isNotEmpty() && !chatBusy) {
          question = text
          draft = ""
          onChat(text)
        }
      }, ::dismissPanel, { question = "理解局部变化"; onVision() }, ::copyReply, ::dragPanel, ::savePanelPosition,
        ::startResize, ::resizePanel, ::finishResize, appChoices, onOpenApp)
    }.also {
      val (w, h) = panelSize(s)
      wm.addView(it, params(w, h, true).apply { softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING })
    }
    layoutPanel()
  }
  private fun copyReply() {
    if (reply.isBlank()) return
    context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("AI 回复", reply))
    Toast.makeText(context, "已复制回复", Toast.LENGTH_SHORT).show()
  }
  private fun compose(content: @Composable () -> Unit): ComposeView {
    val owner = WindowOwner()
    return ComposeView(context).apply {
      setViewTreeLifecycleOwner(owner); setViewTreeSavedStateRegistryOwner(owner)
      owners[this] = owner; setContent(content)
    }
  }
  private fun params(width: Int, height: Int, focusable: Boolean) = WindowManager.LayoutParams(width, height,
    WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
      if (focusable) 0 else WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT).apply {
    gravity = Gravity.TOP or Gravity.LEFT
    setFitInsetsTypes(0)
  }
  private fun screen(): Bounds {
    val metrics = wm.currentWindowMetrics
    val insets = metrics.windowInsets.getInsetsIgnoringVisibility(WindowInsets.Type.systemBars())
    return Bounds(0, insets.top, metrics.bounds.width(), metrics.bounds.height() - insets.bottom)
  }
  private fun dp(value: Int) = (value * context.resources.displayMetrics.density).toInt()
  private fun remove(view: View) {
    if (view is ComposeView) view.disposeComposition()
    owners.remove(view)?.destroy()
    if (view.isAttachedToWindow) wm.removeViewImmediate(view)
  }
  private fun removeBar() {
    imeMonitor.update(false)
    val v = bar ?: return
    v.visibility = View.INVISIBLE
    val p = v.layoutParams as WindowManager.LayoutParams
    if (p.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE == 0) {
      p.flags = p.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE; wm.updateViewLayout(v, p)
    }
  }
  fun destroy() {
    entry.destroy(); imeMonitor.destroy(); listOfNotNull(bar, panel).forEach { remove(it) }; bar = null; panel = null
    keyboardBounds = null; anchor = null; resizeSession = null; firstFramePending = false
  }
}

data class InputOverlayPerformance(val showLatencyMs: Long, val hideLatencyMs: Long, val layoutUpdates: Long, val appearanceCount: Long, val drawnAppearance: Long)
