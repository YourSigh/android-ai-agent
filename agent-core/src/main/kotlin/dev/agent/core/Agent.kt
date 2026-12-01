package dev.agent.core

import dev.agent.perception.*
import kotlinx.coroutines.flow.*

data class Message(val role: String, val content: String)
data class ModelResponse(val text: String)
data class ModelCapabilities(val vision: Boolean = false, val streaming: Boolean = true)
interface ModelProvider {
  val capabilities: ModelCapabilities
  suspend fun chat(messages: List<Message>): ModelResponse
  fun stream(messages: List<Message>): Flow<String>
  suspend fun vision(prompt: String, image: ByteArray): ModelResponse
}
enum class AgentState { STOPPED, OBSERVING, GENERATING, ACTING, ERROR }
sealed interface AgentEvent {
  data class Visual(val event: VisualEvent) : AgentEvent
  data class Failure(val message: String) : AgentEvent
}
class AgentSession {
  private val mutableState = MutableStateFlow(AgentState.STOPPED)
  val state: StateFlow<AgentState> = mutableState.asStateFlow()
  private val mutableEvents = MutableSharedFlow<AgentEvent>(extraBufferCapacity = 32)
  val events: SharedFlow<AgentEvent> = mutableEvents.asSharedFlow()
  fun transition(state: AgentState) { mutableState.value = state }
  fun emit(event: AgentEvent) { mutableEvents.tryEmit(event) }
}
interface Tool { val name: String; suspend fun execute(arguments: Map<String, String>): String }
interface Memory { suspend fun read(key: String): String?; suspend fun write(key: String, value: String) }
class SessionMemory : Memory {
  private val entries = java.util.concurrent.ConcurrentHashMap<String, String>()
  override suspend fun read(key: String) = entries[key]
  override suspend fun write(key: String, value: String) { entries[key] = value }
}
data class AppPolicy(val packageName: String, val observationAllowed: Boolean = true,
  val interactionAllowed: Boolean = true, val autoSubmitAllowed: Boolean = false,
  val cloudUploadAllowed: Boolean = false)
class PolicyStore(private val policies: Map<String, AppPolicy> = emptyMap(), private val blocked: Set<String> = emptySet()) {
  fun forApp(packageName: String): AppPolicy = if (packageName in blocked) {
    AppPolicy(packageName, false, false, false, false)
  } else policies[packageName] ?: AppPolicy(packageName)
}
sealed interface AgentAction {
  data class SetText(val anchor: InputAnchor, val text: String) : AgentAction
  data class Click(val packageName: String, val windowId: Int, val nodeId: String) : AgentAction
  data class Scroll(val packageName: String, val windowId: Int, val forward: Boolean) : AgentAction
  data class Back(val packageName: String, val windowId: Int) : AgentAction
  data class OpenApp(val packageName: String) : AgentAction
}
data class ActionResult(val executed: Boolean, val verified: Boolean, val message: String)
interface ActionVerifier { fun verify(action: AgentAction, before: ScreenState, after: ScreenState): Boolean }
class StateActionVerifier : ActionVerifier {
  override fun verify(action: AgentAction, before: ScreenState, after: ScreenState): Boolean = when (action) {
    is AgentAction.SetText -> after.focusedInput?.let { it.identity == action.anchor.identity && it.text == action.text } == true
    is AgentAction.Back -> before.windowId != after.windowId || before.visibleNodes != after.visibleNodes
    is AgentAction.Click, is AgentAction.Scroll -> before.visibleNodes != after.visibleNodes || before.windowId != after.windowId
    is AgentAction.OpenApp -> after.packageName == action.packageName
  }
}
