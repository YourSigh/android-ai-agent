package dev.agent.action

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.Bundle
import android.view.accessibility.AccessibilityNodeInfo
import dev.agent.androidperception.AccessibilityPerceptionSource
import dev.agent.core.*
import kotlinx.coroutines.delay

/** All calls require a user gesture; generated model output cannot execute actions. */
class AndroidActionRuntime(private val service: AccessibilityService, private val source: AccessibilityPerceptionSource,
  private val policy: (String) -> AppPolicy, private val verifier: ActionVerifier = StateActionVerifier()) {
  suspend fun execute(action: AgentAction, confirmed: Boolean): ActionResult {
    if (!confirmed) return ActionResult(false, false, "需要用户确认")
    val before = source.refresh()
    val pkg = when (action) {
      is AgentAction.SetText -> action.anchor.packageName
      is AgentAction.Click -> action.packageName
      is AgentAction.Scroll -> action.packageName
      is AgentAction.Back -> action.packageName
      is AgentAction.OpenApp -> action.packageName
    }
    if (!policy(pkg).interactionAllowed) return ActionResult(false, false, "此应用禁止操作")
    if (action !is AgentAction.OpenApp && before.packageName != pkg) return ActionResult(false, false, "前台应用已变化")
    val executed = when (action) {
      is AgentAction.SetText -> {
        val current = before.focusedInput
        if (current?.contextKey != action.anchor.contextKey) return ActionResult(false, false, "输入框或草稿已变化，请重新生成")
        source.withNode(action.anchor.nodeId, action.anchor.windowId) { node ->
          node.isFocused && node.isEditable && !node.isPassword && node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,
            Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, action.text) })
        }
      }
      is AgentAction.Back -> before.windowId == action.windowId && service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
      is AgentAction.Click -> source.withNode(action.nodeId, action.windowId) { node ->
        val label = "${node.text?.toString().orEmpty()} ${node.contentDescription?.toString().orEmpty()}"
        !node.isEditable && !Regex("发送|支付|付款|购买|转账|提交|send|submit|pay|buy", RegexOption.IGNORE_CASE).containsMatchIn(label) &&
          node.isVisibleToUser && node.isClickable && node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
      }
      is AgentAction.Scroll -> before.windowId == action.windowId && source.withNode(before.visibleNodes.firstOrNull { it.scrollable }?.id.orEmpty(), action.windowId) {
        it.performAction(if (action.forward) AccessibilityNodeInfo.ACTION_SCROLL_FORWARD else AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD)
      }
      is AgentAction.OpenApp -> service.packageManager.getLaunchIntentForPackage(pkg)?.let {
        service.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true
      } ?: false
    }
    if (!executed) return ActionResult(false, false, "目标不支持操作或页面已变化")
    repeat(6) {
      delay(120)
      if (verifier.verify(action, before, source.refresh())) return ActionResult(true, true, "操作已验证")
    }
    return ActionResult(true, false, "操作已执行，但未能验证结果")
  }
}
