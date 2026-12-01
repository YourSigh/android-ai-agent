package dev.agent.overlay

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

@Composable private fun OverlayTheme(content: @Composable () -> Unit) {
  RuntimeTheme { CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 0.dp, content = content) }
}

// Only the fill is translucent. Text, icon actions, and focus indication stay opaque.
private val SuggestionSurface = Brush.horizontalGradient(listOf(Color(0xE2DEE9FF), Color(0xE2EDD9FF)))
private val SuggestionOutline = Brush.horizontalGradient(listOf(Color(0xD9AEBCF6), Color(0xD7C5A7ED)))
private val ChatOutline = Brush.linearGradient(listOf(Color(0xFFCDD9FA), Color(0xFFE1CFF4)))
private val ChatHeader = Brush.horizontalGradient(listOf(Color(0xFFE6EEFF), Color(0xFFF0E5FD)))
private val ChatMessage = Brush.horizontalGradient(listOf(Color(0xFFEAF0FF), Color(0xFFF1E6FF)))
private val ComposerSurface = Brush.horizontalGradient(listOf(Color(0xFFF3F6FF), Color(0xFFF8F1FE)))

@Composable private fun SmallAction(label: String, glyph: AgentGlyph, enabled: Boolean = true, onClick: () -> Unit) {
  IconButton(onClick, enabled = enabled, modifier = Modifier.size(36.dp).semantics { contentDescription = label }) {
    Glyph(glyph, Modifier.size(18.dp), if (enabled) AgentPalette.Cyan else AgentPalette.Muted.copy(alpha = .4f))
  }
}

@Composable private fun CompactAction(label: String, glyph: AgentGlyph, enabled: Boolean = true, emphasized: Boolean = false, onClick: () -> Unit) {
  val highlighted = enabled && emphasized
  val accent = if (highlighted) Modifier.background(AgentPalette.Accent, RoundedCornerShape(8.dp)) else Modifier
  IconButton(onClick, enabled = enabled, modifier = Modifier.size(30.dp).then(accent).semantics { contentDescription = label }) {
    Glyph(glyph, Modifier.size(16.dp), if (highlighted) Color.White else if (enabled) AgentPalette.Cyan else AgentPalette.Muted.copy(alpha = .4f))
  }
}

data class AppChoice(val label: String, val packageName: String)

@Composable internal fun InputCompanion(text: String, status: String, busy: Boolean, expanded: Boolean,
  showIntro: Boolean, generate: () -> Unit, fill: () -> Unit, collapse: () -> Unit, acknowledge: () -> Unit) {
  OverlayTheme {
    if (expanded) {
      val shape = RoundedCornerShape(16.dp)
      Row(Modifier.fillMaxSize().padding(2.dp).shadow(4.dp, shape, clip = false)
        .background(SuggestionSurface, shape).border(1.dp, SuggestionOutline, shape).padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically) {
        if (busy) CircularProgressIndicator(Modifier.size(15.dp), strokeWidth = 1.5.dp)
        else Glyph(AgentGlyph.SPARKLES, Modifier.size(15.dp), AgentPalette.Purple)
        Spacer(Modifier.width(6.dp))
        Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.Center) {
          Text(text.ifBlank { if (busy) "正在结合上下文生成…" else status }, color = AgentPalette.Text,
            style = MaterialTheme.typography.bodySmall)
        }
        Spacer(Modifier.width(4.dp))
        CompactAction("重新生成", AgentGlyph.REFRESH, !busy, onClick = generate)
        CompactAction("填入", AgentGlyph.FILL, !busy && text.isNotBlank(), emphasized = true, onClick = fill)
        CompactAction("收起建议", AgentGlyph.CLOSE, onClick = collapse)
      }
    } else {
      Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Bottom) {
        if (showIntro) {
          val shape = RoundedCornerShape(14.dp)
          Column(Modifier.fillMaxWidth().weight(1f).background(SuggestionSurface, shape)
            .border(1.dp, SuggestionOutline, shape).padding(horizontal = 12.dp, vertical = 8.dp)) {
            Text("点击星星，让 AI 结合当前上下文\n帮你生成回复内容。", modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()), color = AgentPalette.Text, style = MaterialTheme.typography.bodySmall)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
              TextButton(acknowledge, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp), modifier = Modifier.height(32.dp)) { Text("知道了", style = MaterialTheme.typography.labelSmall) }
            }
          }
          Canvas(Modifier.width(40.dp).height(8.dp)) {
            val tail = Path().apply { moveTo(size.width * .35f, 0f); lineTo(size.width * .65f, 0f); lineTo(size.width * .5f, size.height); close() }
            drawPath(tail, Color(0xE2DEE9FF))
          }
        }
        IconButton(generate, colors = IconButtonDefaults.iconButtonColors(containerColor = androidx.compose.ui.graphics.Color.Transparent), modifier = Modifier.size(40.dp)
          .semantics { contentDescription = "AI 生成回复" }) {
          Glyph(AgentGlyph.SPARKLES, Modifier.size(18.dp), AgentPalette.Purple)
        }
      }
    }
  }
}

@Composable internal fun AssistantChatCard(reply: String, question: String, draft: String, busy: Boolean,
  editDraft: (String) -> Unit, send: () -> Unit, close: () -> Unit, vision: () -> Unit, copy: () -> Unit,
  drag: (Float, Float) -> Unit, dragEnd: () -> Unit,
  resizeStart: () -> Unit, resize: (Float, Float) -> Unit, resizeEnd: () -> Unit,
  apps: List<AppChoice>, chooseApp: (String) -> Unit) {
  OverlayTheme {
    val shape = RoundedCornerShape(22.dp)
    Box(Modifier.fillMaxSize().padding(2.dp).shadow(10.dp, shape, clip = false).clip(shape)
      .background(AgentPalette.Surface).border(1.dp, ChatOutline, shape)) {
      Column(Modifier.fillMaxSize().padding(bottom = 25.dp)) {
        Column(Modifier.fillMaxWidth().background(ChatHeader).padding(horizontal = 11.dp).padding(bottom = 4.dp)) {
          Box(Modifier.fillMaxWidth().height(24.dp).semantics { contentDescription = "拖动聊天小窗" }
            .pointerInput(Unit) {
              detectDragGestures(onDragEnd = dragEnd, onDragCancel = dragEnd) { change, amount ->
                change.consume(); drag(amount.x, amount.y)
              }
            }, contentAlignment = Alignment.Center) {
            Box(Modifier.width(36.dp).height(4.dp).background(AgentPalette.Handle, RoundedCornerShape(50)))
          }
          Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            AgentMark(Modifier.size(31.dp))
            Spacer(Modifier.width(8.dp))
            Text("AI 助手", Modifier.weight(1f), color = AgentPalette.Text, style = MaterialTheme.typography.titleSmall)
            SmallAction("识别局部变化", AgentGlyph.SCAN, !busy, vision)
            SmallAction("收起", AgentGlyph.MINIMIZE, onClick = close)
          }
        }
        HorizontalDivider(color = AgentPalette.Line.copy(alpha = .7f))
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 11.dp).padding(top = 10.dp, bottom = 8.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp)) {
          if (question.isNotBlank()) Text(question, Modifier.align(Alignment.End)
            .background(ChatMessage, RoundedCornerShape(12.dp)).padding(10.dp),
            color = AgentPalette.Text, style = MaterialTheme.typography.bodySmall)
          Text(reply.ifBlank { if (busy) "正在思考…" else "你好，有什么想问的？" },
            Modifier.background(Color(0xFFF3F4FC), RoundedCornerShape(12.dp)).padding(10.dp),
            color = AgentPalette.Text, style = MaterialTheme.typography.bodyMedium)
          apps.forEach { app ->
            OutlinedButton({ chooseApp(app.packageName) }, modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(8.dp)) {
              Column { Text(app.label); Text(app.packageName, style = MaterialTheme.typography.labelSmall, color = AgentPalette.Muted) }
            }
          }
          if (reply.isNotBlank()) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            SmallAction("复制回复", AgentGlyph.COPY, onClick = copy)
          }
        }
        ChatComposer(draft, editDraft, busy, send, Modifier.fillMaxWidth().padding(horizontal = 10.dp))
      }
      // The visible mark is small, while the corner has a larger target separate from Send.
      Canvas(Modifier.align(Alignment.BottomEnd).size(width = 34.dp, height = 25.dp).semantics { contentDescription = "调整小窗大小" }
        .pointerInput(Unit) {
          detectDragGestures(onDragStart = { resizeStart() }, onDragEnd = resizeEnd, onDragCancel = resizeEnd) { change, amount ->
            change.consume(); resize(amount.x, amount.y)
          }
        }) {
        val x = size.width - 8.dp.toPx()
        val y = size.height - 7.dp.toPx()
        val length = 12.dp.toPx()
        val curve = 5.dp.toPx()
        val corner = Path().apply {
          moveTo(x - length, y); lineTo(x - curve, y)
          quadraticTo(x, y, x, y - curve); lineTo(x, y - length)
        }
        drawPath(corner, AgentPalette.Handle, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round))
      }
    }
  }
}


@Composable private fun ChatComposer(draft: String, editDraft: (String) -> Unit, busy: Boolean,
  send: () -> Unit, modifier: Modifier = Modifier) {
  var focused by remember { mutableStateOf(false) }
  val shape = RoundedCornerShape(16.dp)
  val textStyle = MaterialTheme.typography.bodyMedium.copy(color = AgentPalette.Text)
  Row(modifier.heightIn(min = 50.dp).clip(shape).background(ComposerSurface)
    .border(1.dp, if (focused) AgentPalette.Accent else ChatOutline, shape)
    .padding(start = 12.dp, end = 5.dp, top = 4.dp, bottom = 4.dp),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    BasicTextField(
      value = draft, onValueChange = editDraft, maxLines = 3, textStyle = textStyle,
      cursorBrush = SolidColor(AgentPalette.Purple),
      modifier = Modifier.weight(1f).onFocusChanged { focused = it.isFocused },
      decorationBox = { field ->
        Box(Modifier.fillMaxWidth().heightIn(min = 40.dp).padding(vertical = 7.dp), contentAlignment = Alignment.CenterStart) {
          if (draft.isEmpty()) Text("问点什么…", style = textStyle.copy(color = AgentPalette.Muted))
          field()
        }
      },
    )
    val canSend = !busy && draft.isNotBlank()
    val actionShape = RoundedCornerShape(11.dp)
    val fill = if (canSend) Modifier.background(AgentPalette.Accent, actionShape)
      else Modifier.background(Color(0xFFE6E3FA), actionShape)
    IconButton(send, enabled = canSend, modifier = Modifier.size(38.dp).then(fill)
      .semantics { contentDescription = "发送问题" }) {
      if (busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
      else Glyph(AgentGlyph.SEND, Modifier.size(19.dp), if (canSend) Color.White else AgentPalette.Cyan)
    }
  }
}
