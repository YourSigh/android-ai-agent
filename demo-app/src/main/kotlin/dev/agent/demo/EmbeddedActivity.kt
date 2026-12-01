package dev.agent.demo

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.agent.perception.*
import dev.agent.providers.OpenAICompatibleProvider
import dev.agent.runtime.RuntimeSettings
import dev.agent.suggestion.*
import kotlinx.coroutines.*

class EmbeddedActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    setContent { AgentTheme {
      var text by remember { mutableStateOf("") }; var suggestion by remember { mutableStateOf("") }
      var errorMessage by remember { mutableStateOf("") }; var busy by remember { mutableStateOf(false) }; val scope = rememberCoroutineScope()
      Scaffold { padding -> Column(Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Embedded Host", style = MaterialTheme.typography.headlineMedium)
        Text("此演示直接传递上下文，不使用无障碍服务。")
        Text("朋友：周末要不要一起去公园走走？")
        OutlinedTextField(text, { text = it }, label = { Text("你的草稿") }, modifier = Modifier.fillMaxWidth())
        Button(onClick = {
          val settings = RuntimeSettings(this@EmbeddedActivity)
          if (!settings.options().cloudAllowed) { errorMessage = "请先在设置中允许手动请求上传上下文"; return@Button }
          scope.launch {
            busy = true; suggestion = ""; errorMessage = ""
            try {
              val source = EmbeddedPerceptionSource(ScreenState(packageName = packageName,
                focusedInput = InputAnchor(packageName, 0, Bounds(0, 0, 1, 1), true, true, "embedded", text),
                visibleNodes = listOf(UiNode("message", Bounds(0, 0, 1, 1), "朋友：周末要不要一起去公园走走？", null, false, false))))
              suggestion = EmbeddedAgentHost(source, ReplySuggestionController(OpenAICompatibleProvider(settings.provider()))).suggest().first().text
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { errorMessage = e.message ?: "请求失败" }
            finally { busy = false }
          }
        }, enabled = !busy) { Text(if (busy) "生成中…" else "生成建议") }
        Text(suggestion)
        if (errorMessage.isNotBlank()) Text(errorMessage)
        OutlinedButton(onClick = { text = suggestion }, enabled = suggestion.isNotBlank() && !busy) { Text("填入本页草稿") }
      } }
    } }
  }
}
