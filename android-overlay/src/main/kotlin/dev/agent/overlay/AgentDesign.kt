package dev.agent.overlay

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

/** Shared native design tokens for the host settings and system overlays. */
object AgentPalette {
  val Background = Color(0xFFF6F7FE)
  val Surface = Color(0xFFFFFFFF)
  val SurfaceDeep = Color(0xFFF1F3FE)
  val Cyan = Color(0xFF4136A7) // Existing action icon token.
  val Blue = Color(0xFF345BDC)
  val Purple = Color(0xFF683AC8)
  val Green = Color(0xFF216D53)
  val Text = Color(0xFF1D2341)
  val Muted = Color(0xFF5B6480)
  val Line = Color(0xFFD8DEF4)
  val Handle = Color(0xFF858B9F)
  val Accent = Brush.linearGradient(listOf(Color(0xFF2854D7), Color(0xFF7931C8)))
  val Panel = Brush.verticalGradient(listOf(Surface, SurfaceDeep))
}

@Composable fun RuntimeTheme(content: @Composable () -> Unit) {
  MaterialTheme(colorScheme = lightColorScheme(primary = AgentPalette.Cyan, onPrimary = Color.White,
    primaryContainer = Color(0xFFE9EBFF), onPrimaryContainer = AgentPalette.Text,
    secondary = AgentPalette.Purple, tertiary = AgentPalette.Green, background = AgentPalette.Background,
    surface = AgentPalette.Surface, onBackground = AgentPalette.Text, onSurface = AgentPalette.Text,
    surfaceVariant = AgentPalette.SurfaceDeep, onSurfaceVariant = AgentPalette.Muted, outline = AgentPalette.Line,
    outlineVariant = AgentPalette.Line, error = Color(0xFFA32E40)), shapes = Shapes(extraSmall = RoundedCornerShape(12.dp), small = RoundedCornerShape(12.dp), medium = RoundedCornerShape(16.dp), large = RoundedCornerShape(20.dp), extraLarge = RoundedCornerShape(28.dp)), content = content)
}

@Composable fun GradientButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier,
  enabled: Boolean = true, glyph: AgentGlyph? = null) {
  val shape = RoundedCornerShape(12.dp)
  Button(onClick = onClick, enabled = enabled,
    modifier = modifier.background(if (enabled) AgentPalette.Accent else Brush.horizontalGradient(
      listOf(AgentPalette.Line, AgentPalette.Surface)), shape), shape = shape,
    colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent, contentColor = Color.White,
      disabledContainerColor = Color.Transparent, disabledContentColor = AgentPalette.Muted),
    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)) {
    if (glyph != null) { Glyph(glyph, Modifier.size(17.dp), if (enabled) Color.White else AgentPalette.Muted); Spacer(Modifier.width(7.dp)) }
    Text(text, style = MaterialTheme.typography.labelLarge, maxLines = 1)
  }
}

@Composable fun AgentMark(modifier: Modifier = Modifier) {
  Box(modifier.background(AgentPalette.Accent, RoundedCornerShape(9.dp)), contentAlignment = Alignment.Center) {
    Glyph(AgentGlyph.SPARKLES, Modifier.fillMaxSize(.65f), Color.White)
  }
}

enum class AgentGlyph { SPARKLES, REFRESH, CLOSE, SEND, GEAR, EYE, SCAN, SHIELD, BUBBLE, EDGE, COPY, FILL, MINIMIZE }

/** Small vector strokes, so the visual language does not depend on font emoji. */
@Composable fun Glyph(kind: AgentGlyph, modifier: Modifier = Modifier, tint: Color = AgentPalette.Cyan) {
  Canvas(modifier) {
    val unit = size.minDimension / 24f
    val stroke = Stroke(1.6f * unit, cap = StrokeCap.Round, join = StrokeJoin.Round)
    fun line(x1: Float, y1: Float, x2: Float, y2: Float) = drawLine(tint, Offset(x1 * unit, y1 * unit), Offset(x2 * unit, y2 * unit), stroke.width, StrokeCap.Round)
    fun path(vararg points: Pair<Float, Float>, fill: Boolean = false) {
      val p = Path(); points.forEachIndexed { i, xy -> if (i == 0) p.moveTo(xy.first * unit, xy.second * unit) else p.lineTo(xy.first * unit, xy.second * unit) }
      if (fill) { p.close(); drawPath(p, tint) } else drawPath(p, tint, style = stroke)
    }
    when (kind) {
      AgentGlyph.SPARKLES -> {
        path(12f to 2f, 14.8f to 8.6f, 21f to 11f, 14.8f to 13.5f, 12f to 20f, 9.2f to 13.5f, 3f to 11f, 9.2f to 8.6f, fill = true)
        line(20f, 17f, 20f, 23f); line(17f, 20f, 23f, 20f)
      }
      AgentGlyph.CLOSE -> { line(6f, 6f, 18f, 18f); line(18f, 6f, 6f, 18f) }
      AgentGlyph.REFRESH -> {
        drawArc(tint, 45f, 275f, false, Offset(4f * unit, 4f * unit), androidx.compose.ui.geometry.Size(16f * unit, 16f * unit), style = stroke)
        path(15f to 2f, 20f to 4f, 18f to 9f)
      }
      AgentGlyph.SEND -> { path(3f to 10f, 21f to 3f, 14f to 21f, 10f to 14f, 3f to 10f); line(10f, 14f, 21f, 3f) }
      AgentGlyph.GEAR -> {
        drawCircle(tint, 7f * unit, Offset(12f * unit, 12f * unit), style = stroke)
        drawCircle(tint, 2.6f * unit, Offset(12f * unit, 12f * unit), style = stroke)
        for (i in 0 until 8) {
          val a = i * Math.PI / 4
          line((12 + kotlin.math.cos(a) * 7).toFloat(), (12 + kotlin.math.sin(a) * 7).toFloat(),
            (12 + kotlin.math.cos(a) * 10).toFloat(), (12 + kotlin.math.sin(a) * 10).toFloat())
        }
      }
      AgentGlyph.EYE -> {
        val p = Path().apply { moveTo(2f * unit, 12f * unit); quadraticTo(12f * unit, -1f * unit, 22f * unit, 12f * unit); quadraticTo(12f * unit, 25f * unit, 2f * unit, 12f * unit) }
        drawPath(p, tint, style = stroke); drawCircle(tint, 3f * unit, Offset(12f * unit, 12f * unit), style = stroke)
      }
      AgentGlyph.SCAN -> {
        path(3f to 8f, 3f to 3f, 8f to 3f)
        path(16f to 3f, 21f to 3f, 21f to 8f)
        path(21f to 16f, 21f to 21f, 16f to 21f)
        path(8f to 21f, 3f to 21f, 3f to 16f)
        path(12f to 7f, 13.5f to 10.5f, 17f to 12f, 13.5f to 13.5f,
          12f to 17f, 10.5f to 13.5f, 7f to 12f, 10.5f to 10.5f, fill = true)
      }
      AgentGlyph.SHIELD -> path(12f to 2f, 21f to 6f, 20f to 15f, 12f to 22f, 4f to 15f, 3f to 6f, 12f to 2f)
      AgentGlyph.BUBBLE -> { drawCircle(tint, 8f * unit, Offset(12f * unit, 11f * unit), style = stroke); path(5f to 16f, 3f to 22f, 10f to 19f) }
      AgentGlyph.COPY -> { path(8f to 7f, 20f to 7f, 20f to 21f, 8f to 21f, 8f to 7f); path(15f to 7f, 15f to 3f, 3f to 3f, 3f to 16f, 8f to 16f) }
      AgentGlyph.FILL -> {
        path(10f to 5f, 21f to 5f, 21f to 19f, 10f to 19f)
        line(3f, 12f, 16f, 12f)
        path(12f to 8f, 16f to 12f, 12f to 16f)
        line(18f, 8f, 18f, 16f)
      }
      AgentGlyph.MINIMIZE -> line(5f, 12f, 19f, 12f)
      AgentGlyph.EDGE -> { line(8f, 3f, 8f, 21f); line(13f, 7f, 18f, 12f); line(18f, 12f, 13f, 17f) }
    }
  }
}
