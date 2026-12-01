package dev.agent.androidperception

import android.accessibilityservice.AccessibilityService
import android.graphics.Rect
import android.text.InputType
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import dev.agent.perception.*
import kotlinx.coroutines.flow.*

/** Live nodes never escape this Android boundary; snapshots omit password subtrees. */
class AccessibilityPerceptionSource(private val service: AccessibilityService,
  private val observationAllowed: (String) -> Boolean) : PerceptionSource {
  private val mutable = MutableStateFlow(ScreenState())
  override val states = mutable.asStateFlow()
  override suspend fun currentState() = refresh()
  private fun applicationRoot(): AccessibilityNodeInfo? {
    val applications = service.windows.filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }.sortedByDescending { it.layer }
    return (applications.firstOrNull { it.isActive || it.isFocused }
      ?: applications.firstOrNull { it.id == mutable.value.windowId } ?: applications.firstOrNull())?.root
  }
  fun refresh(): ScreenState = commit(scan())
  /** Expensive tree reading may run off the UI thread. Publication stays with the caller. */
  fun scan(): ScreenState {
    val root = applicationRoot()
    if (root == null) return ScreenState()
    try {
      val pkg = root.packageName?.toString() ?: return ScreenState()
      if (!observationAllowed(pkg)) return ScreenState()
      val nodes = mutableListOf<UiNode>(); var input: InputAnchor? = focusedAnchor(root, pkg)
      visit(root) { node, path ->
        if (node.isVisibleToUser) {
          val rect = Rect(); node.getBoundsInScreen(rect)
          val bounds = Bounds(rect.left, rect.top, rect.right, rect.bottom)
          val id = "${node.viewIdResourceName ?: node.className}:$path"
          val text = node.text?.toString()?.take(2000)
          nodes += UiNode(id, bounds, text, node.contentDescription?.toString()?.take(500), node.isEditable, node.isClickable, node.isScrollable)
          if (input == null && node.isFocused && node.isEditable && node.isEnabled && !password(node) && node.actionList.any { it.id == AccessibilityNodeInfo.ACTION_SET_TEXT }) {
            input = InputAnchor(pkg, root.windowId, bounds, true, true, id, text.orEmpty())
          }
        }
      }
      val old = mutable.value
      val state = ScreenState(pkg, timestamp = System.currentTimeMillis(), revision = old.revision + 1,
        windowId = root.windowId, focusedInput = input, visibleNodes = nodes,
        changedRegions = if (old.packageName == pkg && old.windowId == root.windowId) old.changedRegions else emptyList())
      return state
    } finally { root.recycle() }
  }
  fun commit(snapshot: ScreenState, expectedRevision: Long? = null): ScreenState {
    val current = mutable.value
    if (expectedRevision != null && expectedRevision != current.revision) return current
    return snapshot.copy(revision = current.revision + 1,
      changedRegions = if (snapshot.packageName == current.packageName && snapshot.windowId == current.windowId) current.changedRegions else emptyList())
      .also { mutable.value = it }
  }
  /** Find the focused editable node and its ancestor path without walking the whole screen. */
  fun refreshInputAnchor(): InputAnchor? {
    val root = applicationRoot() ?: return clear().focusedInput
    try {
      val pkg = root.packageName?.toString() ?: return clear().focusedInput
      if (!observationAllowed(pkg)) return clear().focusedInput
      val anchor = focusedAnchor(root, pkg)
      val old = mutable.value
      if (old.packageName != pkg || old.windowId != root.windowId || old.focusedInput != anchor) {
        mutable.value = old.copy(packageName = pkg, windowId = root.windowId, focusedInput = anchor, revision = old.revision + 1,
          visibleNodes = if (old.packageName == pkg && old.windowId == root.windowId) old.visibleNodes else emptyList(),
          changedRegions = if (old.packageName == pkg && old.windowId == root.windowId) old.changedRegions else emptyList())
      }
      return anchor
    } finally { root.recycle() }
  }
  private fun password(node: AccessibilityNodeInfo): Boolean {
    if (node.isPassword) return true
    val type = node.inputType
    val variation = type and InputType.TYPE_MASK_VARIATION
    return ((type and InputType.TYPE_MASK_CLASS) == InputType.TYPE_CLASS_TEXT && variation in setOf(
      InputType.TYPE_TEXT_VARIATION_PASSWORD, InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD, InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD)) ||
      ((type and InputType.TYPE_MASK_CLASS) == InputType.TYPE_CLASS_NUMBER && variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD)
  }
  /** Focus discovery is independent of the visible-context traversal budget. Never cache live nodes. */
  private fun focusedAnchor(root: AccessibilityNodeInfo, pkg: String,
    use: ((AccessibilityNodeInfo, InputAnchor) -> Unit)? = null): InputAnchor? {
    val node = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) ?: return null
    val parents = mutableListOf<AccessibilityNodeInfo>()
    try {
      if (!node.isFocused || !node.isEditable || !node.isEnabled || password(node) || !node.isVisibleToUser ||
        node.windowId != root.windowId || node.packageName?.toString() != pkg ||
        node.actionList.none { it.id == AccessibilityNodeInfo.ACTION_SET_TEXT }) return null
      val indices = mutableListOf<Int>()
      var cursor = node
      if (password(root)) return null
      while (cursor != root && indices.size < 30) {
        val parent = cursor.parent ?: return null
        parents += parent
        if (password(parent) || parent.windowId != root.windowId || parent.packageName?.toString() != pkg) return null
        var index = -1
        for (i in 0 until parent.childCount) {
          val child = parent.getChild(i) ?: continue
          try { if (child == cursor) index = i } finally { child.recycle() }
          if (index >= 0) break
        }
        if (index < 0) return null
        indices += index; cursor = parent
      }
      if (cursor != root) return null
      val rect = Rect().also(node::getBoundsInScreen)
      if (rect.isEmpty) return null
      val path = "0" + indices.asReversed().joinToString("") { "/$it" }
      val anchor = InputAnchor(pkg, root.windowId, Bounds(rect.left, rect.top, rect.right, rect.bottom), true, true,
        "${node.viewIdResourceName ?: node.className}:$path", node.text?.toString()?.take(2000).orEmpty())
      use?.invoke(node, anchor)
      return anchor
    } finally { parents.forEach { it.recycle() }; node.recycle() }
  }
  fun clear(): ScreenState = ScreenState(revision = mutable.value.revision + 1).also { mutable.value = it }
  fun publishRegions(regions: List<RegionOfInterest>) { mutable.value = mutable.value.copy(changedRegions = regions) }
  fun withNode(id: String, windowId: Int, operation: (AccessibilityNodeInfo) -> Boolean): Boolean {
    val root = applicationRoot() ?: return false
    try {
      if (root.windowId != windowId || !observationAllowed(root.packageName.toString())) return false
      var result = false; var found = false
      focusedAnchor(root, root.packageName.toString()) { node, anchor ->
        if (anchor.nodeId == id) { found = true; result = operation(node) }
      }
      if (found) return result
      visit(root) { node, path ->
        if (!found && "${node.viewIdResourceName ?: node.className}:$path" == id) {
          found = true; result = operation(node)
        }
      }
      return result
    } finally { root.recycle() }
  }
  private fun visit(root: AccessibilityNodeInfo, operation: (AccessibilityNodeInfo, String) -> Unit) {
    var count = 0
    fun walk(node: AccessibilityNodeInfo, path: String, depth: Int) {
      if (count++ >= 400 || depth > 30 || password(node)) return
      operation(node, path)
      for (i in 0 until node.childCount) {
        val child = node.getChild(i) ?: continue
        try { walk(child, "$path/$i", depth + 1) } finally { child.recycle() }
      }
    }
    walk(root, "0", 0)
  }
}

class InputAnchorTracker(private val source: AccessibilityPerceptionSource) {
  val states get() = source.states
  fun refresh() = source.refresh().focusedInput
}
