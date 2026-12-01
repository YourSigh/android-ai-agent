package dev.agent.perception

import kotlinx.coroutines.flow.StateFlow

data class Bounds(val left: Int, val top: Int, val right: Int, val bottom: Int) {
  val width get() = (right - left).coerceAtLeast(0)
  val height get() = (bottom - top).coerceAtLeast(0)
}
data class InputAnchor(val packageName: String, val windowId: Int, val bounds: Bounds,
  val editable: Boolean, val focused: Boolean, val nodeId: String, val text: String) {
  val identity get() = "$packageName:$windowId:$nodeId"
  val contextKey get() = "$identity:$text"
}
data class UiNode(val id: String, val bounds: Bounds, val text: String?, val description: String?,
  val editable: Boolean, val clickable: Boolean, val scrollable: Boolean = false)
data class RegionOfInterest(val bounds: Bounds, val changeScore: Float)
data class ScreenDiff(val changedRatio: Float, val regions: List<RegionOfInterest>)
data class ScreenFrame(val width: Int, val height: Int, val gray: ByteArray, val timestamp: Long)
data class AttentionTarget(val bounds: Bounds?, val semanticId: String?, val weight: Float)
data class ScreenState(val packageName: String? = null, val activityName: String? = null,
  val timestamp: Long = 0, val revision: Long = 0, val windowId: Int = -1,
  val focusedInput: InputAnchor? = null, val visibleNodes: List<UiNode> = emptyList(),
  val changedRegions: List<RegionOfInterest> = emptyList())
sealed interface VisualEvent {
  data class WindowChanged(val packageName: String?) : VisualEvent
  data class ContentChanged(val packageName: String?) : VisualEvent
  data class InputFocused(val anchor: InputAnchor?) : VisualEvent
  data class ScreenRegionChanged(val diff: ScreenDiff) : VisualEvent
}
interface PerceptionSource {
  val states: StateFlow<ScreenState>
  suspend fun currentState(): ScreenState
}
