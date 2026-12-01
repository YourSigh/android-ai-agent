package dev.agent.overlay

import android.content.Context
import android.content.ComponentCallbacks
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.view.*
import android.widget.FrameLayout
import android.widget.ImageView
import dev.agent.androidoverlay.R
import kotlin.math.abs

/** 42dp floating button and 8dp edge handle, with separate saved positions. */
internal class FloatingEntry(private val context: Context, private val open: () -> Unit) {
  private val wm = context.getSystemService(WindowManager::class.java)
  private val prefs = context.getSharedPreferences("assistant_entry", Context.MODE_PRIVATE)
  private val handler = Handler(Looper.getMainLooper())
  private var view: View? = null
  private var customIcon: Bitmap? = null
  private var refreshIcon: (() -> Unit)? = null
  /** Update in place: do not recreate windows, reset position or change visibility. */
  fun icon(bitmap: Bitmap?) { customIcon = bitmap; refreshIcon?.invoke() }
  private var edge = false
  private var hidden = false
  private var pending: Runnable? = null
  private var configuration: ComponentCallbacks? = null
  private fun dp(v: Int) = (v * context.resources.displayMetrics.density).toInt()
  private fun bounds(): android.graphics.Rect {
    val m = wm.currentWindowMetrics
    val i = m.windowInsets.getInsetsIgnoringVisibility(WindowInsets.Type.systemBars())
    return android.graphics.Rect(0, i.top, m.bounds.width(), m.bounds.height() - i.bottom)
  }
  fun mode(value: Boolean) { if (edge != value) { destroy(); edge = value }; show() }
  fun hide(value: Boolean) { hidden = value; view?.visibility = if (value) View.INVISIBLE else View.VISIBLE }
  fun show() {
    if (view != null) return
    val prefix = if (edge) "edge" else "ball"
    var left = prefs.getBoolean("${prefix}_left", false)
    val handle = View(context).apply {
      background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(0xFF4D8DFF.toInt(), 0xFF8C63FF.toInt())).apply { cornerRadius = dp(8).toFloat() }
    }
    val floatingIcon = ImageView(context).apply {
      setImageResource(R.drawable.agent_floating_star); scaleType = ImageView.ScaleType.FIT_CENTER
      setPadding(dp(1), dp(1), dp(1), dp(1)); alpha = .96f; elevation = dp(7).toFloat()
    }
    fun updateIcon() {
      val image = customIcon
      if (image != null) floatingIcon.setImageBitmap(image)
      else floatingIcon.setImageResource(R.drawable.agent_floating_star)
    }
    refreshIcon = ::updateIcon
    updateIcon()
    val root: View = if (edge) FrameLayout(context).apply {
      addView(handle, FrameLayout.LayoutParams(dp(8), dp(68), if (left) Gravity.LEFT else Gravity.RIGHT)); elevation = dp(6).toFloat()
    } else floatingIcon
    root.contentDescription = if (edge) "AI 侧边条，向内滑动打开，长按拖动" else "AI 悬浮球，点击打开，拖动调整位置"
    val p = WindowManager.LayoutParams(dp(if (edge) 20 else 42), dp(if (edge) 68 else 42),
      WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
      WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
      PixelFormat.TRANSLUCENT).apply { gravity = Gravity.TOP or Gravity.LEFT }
    fun align() {
      val b = bounds(); p.x = if (left) b.left else b.right - p.width
      p.y = p.y.coerceIn(b.top, (b.bottom - p.height).coerceAtLeast(b.top))
      updateIcon()
      if (edge) handle.layoutParams = FrameLayout.LayoutParams(dp(8), dp(68), if (left) Gravity.LEFT else Gravity.RIGHT)
    }
    val b = bounds(); p.y = b.top + ((b.height() - p.height) * prefs.getFloat("${prefix}_y", .45f)).toInt(); align()
    fun update() { if (root.isAttachedToWindow) wm.updateViewLayout(root, p) }
    fun save() { val s = bounds(); prefs.edit().putBoolean("${prefix}_left", left).putFloat("${prefix}_y", ((p.y - s.top).toFloat() / (s.height() - p.height).coerceAtLeast(1)).coerceIn(0f, 1f)).apply() }
    var x = 0f; var y = 0f; var startY = 0; var startX = 0; var moved = false; var dragging = false; var inward = false
    root.setOnClickListener { open() }
    root.setOnTouchListener { _, e ->
      when (e.actionMasked) {
        MotionEvent.ACTION_DOWN -> {
          x = e.rawX; y = e.rawY; startY = p.y; startX = p.x; moved = false; dragging = false; inward = false
          if (edge) {
            pending = Runnable { dragging = true; p.width = dp(24); handle.layoutParams = FrameLayout.LayoutParams(dp(24), dp(68)); align(); handle.layoutParams = FrameLayout.LayoutParams(dp(24), dp(68)); update(); root.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS) }
            handler.postDelayed(pending!!, 320)
          }; true
        }
        MotionEvent.ACTION_MOVE -> {
          val dx = e.rawX - x; val dy = e.rawY - y
          if (edge && !dragging) {
            if ((if (left) dx else -dx) > dp(24)) inward = true
            if (abs(dx) + abs(dy) > dp(16)) { pending?.let(handler::removeCallbacks); pending = null }
          } else if (dragging || abs(dx) + abs(dy) > dp(8)) {
            moved = true; p.y = startY + dy.toInt()
            if (edge) { left = e.rawX < bounds().centerX(); align(); handle.layoutParams = FrameLayout.LayoutParams(dp(24), dp(68)) }
            else { p.x = (startX + dx.toInt()).coerceIn(0, (bounds().right - p.width).coerceAtLeast(0)); p.y = p.y.coerceIn(bounds().top, bounds().bottom - p.height) }
            update()
          }; true
        }
        MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
          pending?.let(handler::removeCallbacks); pending = null
          val click = e.actionMasked == MotionEvent.ACTION_UP && !edge && !moved
          val swipe = e.actionMasked == MotionEvent.ACTION_UP && edge && inward && !dragging
          if (!edge) { left = p.x + p.width / 2 < bounds().centerX() }
          p.width = dp(if (edge) 20 else 42); align(); update(); save()
          if (click) root.performClick() else if (swipe) open()
          true
        }
        else -> false
      }
    }
    // Keep the narrow handle's inward swipe from becoming Android's back gesture.
    if (edge) root.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
      root.systemGestureExclusionRects = listOf(android.graphics.Rect(0, 0, root.width, root.height))
    }
    view = root; wm.addView(root, p); hide(hidden)
    configuration = object : ComponentCallbacks {
      override fun onLowMemory() = Unit
      override fun onConfigurationChanged(newConfig: Configuration) {
        handler.post {
          if (view !== root) return@post
          val s = bounds()
          p.y = s.top + ((s.height() - p.height) * prefs.getFloat("${prefix}_y", .45f)).toInt()
          align(); update()
        }
      }
    }.also(context::registerComponentCallbacks)
  }
  fun destroy() { refreshIcon = null; configuration?.let(context::unregisterComponentCallbacks); configuration = null; pending?.let(handler::removeCallbacks); pending = null; view?.let { if (it.isAttachedToWindow) wm.removeViewImmediate(it) }; view = null }
}
