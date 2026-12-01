package dev.agent.runtime

import android.graphics.Bitmap
import dev.agent.perception.Bounds
import java.io.ByteArrayOutputStream

/** Reply-only encoder; does not depend on the sidebar's evolving ROI encoder API. */
object InputReplyImageEncoder {
  fun jpeg(source: Bitmap, bounds: Bounds): ByteArray {
    require(bounds.left >= 0 && bounds.top >= 0 && bounds.right <= source.width && bounds.bottom <= source.height && bounds.width > 0 && bounds.height > 0)
    val crop = Bitmap.createBitmap(source, bounds.left, bounds.top, bounds.width, bounds.height)
    val factor = minOf(1f, 1600f / maxOf(crop.width, crop.height))
    val scaled = if (factor < 1f) Bitmap.createScaledBitmap(crop, (crop.width * factor).toInt().coerceAtLeast(1), (crop.height * factor).toInt().coerceAtLeast(1), true) else crop
    return try {
      ByteArrayOutputStream().use { output ->
        check(scaled.compress(Bitmap.CompressFormat.JPEG, 80, output)) { "截图编码失败，未发送页面" }
        output.toByteArray().also { require(it.isNotEmpty() && it.size <= 4 * 1024 * 1024) { "截图过大，未发送页面" } }
      }
    } finally { if (scaled !== crop) scaled.recycle(); if (crop !== source) crop.recycle() }
  }
}
