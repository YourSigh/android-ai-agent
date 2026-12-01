package dev.agent.androidperception

import android.accessibilityservice.AccessibilityService
import android.graphics.Bitmap
import android.os.Build
import android.view.Display
import dev.agent.perception.*
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.ByteArrayOutputStream
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** API 30–33 caller must hide overlays first. Secure windows are never bypassed. */
class ScreenshotProvider(private val service: AccessibilityService) {
  suspend fun capture(windowId: Int): Bitmap = suspendCancellableCoroutine { continuation ->
    val callback = object : AccessibilityService.TakeScreenshotCallback {
      override fun onSuccess(result: AccessibilityService.ScreenshotResult) {
        val buffer = result.hardwareBuffer
        try {
          val hardware = Bitmap.wrapHardwareBuffer(buffer, result.colorSpace)
          val bitmap = hardware?.copy(Bitmap.Config.ARGB_8888, false)
          hardware?.recycle()
          if (bitmap == null) {
            if (continuation.isActive) continuation.resumeWithException(IllegalStateException("截图解码失败"))
          } else continuation.resume(bitmap) { _, value, _ -> value.recycle() }
        } finally { buffer.close() }
      }
      override fun onFailure(errorCode: Int) {
        if (continuation.isActive) continuation.resumeWithException(IllegalStateException(
          when (errorCode) {
            3 -> "截图过于频繁，请稍后重试"
            6 -> "此页面禁止截图"
            else -> "截图不可用（$errorCode）"
          }))
      }
    }
    if (Build.VERSION.SDK_INT >= 34 && windowId >= 0) service.takeScreenshotOfWindow(windowId, service.mainExecutor, callback)
    else service.takeScreenshot(Display.DEFAULT_DISPLAY, service.mainExecutor, callback)
  }
}
class RoiExtractor {
  fun jpeg(bitmap: Bitmap, bounds: Bounds, maxEdge: Int = 1024): ByteArray {
    val left = bounds.left.coerceIn(0, bitmap.width - 1)
    val top = bounds.top.coerceIn(0, bitmap.height - 1)
    val right = bounds.right.coerceIn(left + 1, bitmap.width)
    val bottom = bounds.bottom.coerceIn(top + 1, bitmap.height)
    val crop = Bitmap.createBitmap(bitmap, left, top, right - left, bottom - top)
    val factor = minOf(1f, maxEdge.toFloat() / maxOf(crop.width, crop.height))
    val scaled = if (factor < 1f) Bitmap.createScaledBitmap(crop,
      (crop.width * factor).toInt().coerceAtLeast(1), (crop.height * factor).toInt().coerceAtLeast(1), true) else crop
    return try { ByteArrayOutputStream().use { scaled.compress(Bitmap.CompressFormat.JPEG, 80, it); it.toByteArray() } }
    finally { if (scaled !== crop) scaled.recycle(); if (crop !== bitmap) crop.recycle() }
  }
}
class AndroidScreenDiffDetector {
  private val detector = ScreenDiffDetector()
  private var previous: ScreenFrame? = null
  private var identity: String? = null
  @Synchronized fun reset() { previous = null; identity = null }
  @Synchronized fun compare(bitmap: Bitmap, windowKey: String, originX: Int = 0, originY: Int = 0): ScreenDiff {
    if (identity != windowKey) { previous = null; identity = windowKey }
    val width = minOf(160, bitmap.width)
    val height = (bitmap.height.toFloat() * width / bitmap.width).toInt().coerceAtLeast(1)
    val small = Bitmap.createScaledBitmap(bitmap, width, height, true)
    val pixels = IntArray(width * height); small.getPixels(pixels, 0, width, 0, 0, width, height)
    if (small !== bitmap) small.recycle()
    val gray = ByteArray(pixels.size) { i ->
      val p = pixels[i]; (((p shr 16 and 255) * 30 + (p shr 8 and 255) * 59 + (p and 255) * 11) / 100).toByte()
    }
    val frame = ScreenFrame(width, height, gray, System.currentTimeMillis())
    val diff = detector.compare(previous, frame); previous = frame
    return diff.copy(regions = diff.regions.map { region ->
      val b = region.bounds
      region.copy(bounds = Bounds(originX + b.left * bitmap.width / width, originY + b.top * bitmap.height / height,
        originX + b.right * bitmap.width / width, originY + b.bottom * bitmap.height / height))
    })
  }
}
