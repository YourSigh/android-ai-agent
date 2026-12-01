package dev.agent.overlay

import android.content.Context
import android.graphics.*
import android.view.*
import dev.agent.perception.*

class DebugOverlay(context: Context) {
  private val wm = context.getSystemService(WindowManager::class.java)
  private val location = IntArray(2)
  private val paint = Paint().apply { style = Paint.Style.STROKE; strokeWidth = 3f }
  private val view = object : View(context) {
    override fun onDraw(canvas: Canvas) {
      super.onDraw(canvas)
      getLocationOnScreen(location)
      canvas.save(); canvas.translate(-location[0].toFloat(), -location[1].toFloat())
      paint.color = Color.GREEN
      anchor?.let { canvas.drawRect(it.left.toFloat(), it.top.toFloat(), it.right.toFloat(), it.bottom.toFloat(), paint) }
      paint.color = Color.MAGENTA
      regions.forEach { val b = it.bounds; canvas.drawRect(b.left.toFloat(), b.top.toFloat(), b.right.toFloat(), b.bottom.toFloat(), paint) }
      canvas.restore()
    }
  }
  private var anchor: Bounds? = null
  private var regions: List<RegionOfInterest> = emptyList()
  fun update(state: ScreenState, enabled: Boolean) {
    anchor = state.focusedInput?.bounds; regions = state.changedRegions
    if (!enabled) { destroy(); return }
    if (!view.isAttachedToWindow) wm.addView(view, WindowManager.LayoutParams(
      WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
      WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
      WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
      PixelFormat.TRANSLUCENT).apply { gravity = Gravity.TOP or Gravity.LEFT; setFitInsetsTypes(0) })
    view.invalidate()
  }
  fun hide(value: Boolean) { view.visibility = if (value) View.INVISIBLE else View.VISIBLE }
  fun destroy() { if (view.isAttachedToWindow) wm.removeViewImmediate(view) }
}
