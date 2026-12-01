package dev.agent.demo

import android.app.Instrumentation
import android.app.UiAutomation
import android.content.Intent
import android.content.pm.ActivityInfo
import android.graphics.Rect
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.EditText
import android.view.inputmethod.InputMethodManager
import dev.agent.runtime.AgentAccessibilityService
import dev.agent.runtime.RuntimeSettings
import dev.agent.runtime.ChatScreenConsentStore
import dev.agent.providers.ProviderConfig
import java.io.File

/** Device regression smoke test using fixture data and preserving the real accessibility service. */
class UiSmokeInstrumentation : Instrumentation() {
  private var dockedKeyboard = true
  private var uiOnly = false
  override fun onCreate(arguments: Bundle?) {
    super.onCreate(arguments)
    dockedKeyboard = arguments?.getString("keyboard_mode") != "original"
    uiOnly = arguments?.getString("ui_only") == "true"
    start()
  }
  override fun onStart() {
    val result = Bundle()
    val originalIme = android.provider.Settings.Secure.getString(targetContext.contentResolver, android.provider.Settings.Secure.DEFAULT_INPUT_METHOD)
    val automation = getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES)
    fun shell(command: String) = android.os.ParcelFileDescriptor.AutoCloseInputStream(automation.executeShellCommand(command)).bufferedReader().use { it.readText() }
    var resultCode = 0
    try {
      if (dockedKeyboard) {
        shell("ime enable dev.agent.demo.test/dev.agent.demo.TestKeyboard")
        shell("ime set dev.agent.demo.test/dev.agent.demo.TestKeyboard")
      }
      automation.serviceInfo = automation.serviceInfo.apply { flags = flags or android.accessibilityservice.AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS }
      shell("settings put secure show_ime_with_hard_keyboard 1")
      SystemClock.sleep(400)
      val uiPrefs = targetContext.getSharedPreferences("assistant_ui", android.content.Context.MODE_PRIVATE)
      uiPrefs.edit().clear().commit()
      targetContext.getSharedPreferences("assistant_entry", android.content.Context.MODE_PRIVATE).edit().clear().commit()
      val settings = RuntimeSettings(targetContext)
      check(settings.provider().apiKey.isBlank()) { "This smoke test only runs with empty credentials" }
      // Instrumentation restarts the target process; rebind its already-enabled fixture service.
      val configured = android.provider.Settings.Secure.getString(targetContext.contentResolver, android.provider.Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
      check(configured == "dev.agent.demo/dev.agent.runtime.AgentAccessibilityService") { "Use a dedicated emulator with only the fixture service enabled" }
      shell("settings put secure enabled_accessibility_services null")
      SystemClock.sleep(300)
      shell("settings put secure enabled_accessibility_services dev.agent.demo/dev.agent.runtime.AgentAccessibilityService")
      waitFor("service connected") { AgentAccessibilityService.connected != null }
      fun configure(edge: Boolean) = runOnMainSync {
        settings.saveOptions(settings.options().copy(edgeEntry = edge, cloudAllowed = false, debugBounds = false, screenshots = false))
        AgentAccessibilityService.connected!!.reloadSettings()
        AgentAccessibilityService.connected!!.startObserver()
      }
      // Synthetic icon contract: normalize size, retain old icon on invalid replacement, restore safely.
      val iconFixture = File(targetContext.cacheDir, "qa-icon.png")
      val invalidIcon = File(targetContext.cacheDir, "qa-invalid-icon.txt")
      settings.clearFloatingIcon()
      val fixtureBitmap = Bitmap.createBitmap(1024, 512, Bitmap.Config.ARGB_8888)
      fixtureBitmap.eraseColor(Color.TRANSPARENT)
      val canvas = android.graphics.Canvas(fixtureBitmap)
      val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(112, 70, 220) }
      canvas.drawCircle(512f, 256f, 220f, paint)
      iconFixture.outputStream().use { check(fixtureBitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
      fixtureBitmap.recycle()
      try {
        settings.setFloatingIcon(Uri.fromFile(iconFixture))
        val normalized = checkNotNull(settings.loadFloatingIcon())
        check(normalized.width == 512 && normalized.height == 256) { "Custom icon was not bounded to 512px" }
        check(Color.alpha(normalized.getPixel(0, 0)) == 0) { "Icon transparency was lost" }
        normalized.recycle()
        val previousIcon = checkNotNull(settings.floatingIconFile).readBytes()
        invalidIcon.writeText("Not an image")
        check(runCatching { settings.setFloatingIcon(Uri.fromFile(invalidIcon)) }.isFailure) { "Invalid image accepted" }
        check(checkNotNull(settings.floatingIconFile).readBytes().contentEquals(previousIcon)) { "Invalid replacement destroyed previous icon" }
        check(runCatching { settings.setFloatingIcon(Uri.parse("https://example.invalid/icon.png")) }.isFailure) { "Remote icon URI accepted" }
        check(checkNotNull(settings.floatingIconFile).readBytes().contentEquals(previousIcon))
        configure(false)
        val customMain = startActivitySync(Intent(targetContext, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        runOnMainSync { customMain.window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
        SystemClock.sleep(700)
        reveal(automation, "当前悬浮图标")
        waitFor("custom icon preview loaded") { node(automation, "当前悬浮图标") != null }
        screenshot(automation, "settings-custom-icon.png")
        runOnMainSync { customMain.window.addFlags(WindowManager.LayoutParams.FLAG_SECURE); customMain.finish() }
      } finally {
        settings.clearFloatingIcon()
        iconFixture.delete(); invalidIcon.delete()
      }
      check(settings.floatingIconFile == null && settings.loadFloatingIcon() == null) { "Default icon restore failed" }
      configure(false)
      val main = startActivitySync(Intent(targetContext, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
      // Only empty fixture settings may be captured; production retains FLAG_SECURE.
      runOnMainSync { main.window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
      SystemClock.sleep(700)
      screenshot(automation, "settings-home.png")
      reveal(automation, "隐私与应用排除，展开")
      tap(automation, "隐私与应用排除，展开")
      waitFor("隐私与应用排除 收起") { node(automation, "隐私与应用排除，收起") != null }
      reveal(automation, "保存排除名单")
      waitFor("privacy section expanded") { node(automation, "保存排除名单") != null }
      screenshot(automation, "settings-privacy.png")
      reveal(automation, "隐私与应用排除，收起", forward = false)
      tap(automation, "隐私与应用排除，收起")
      waitFor("隐私与应用排除 展开") { node(automation, "隐私与应用排除，展开") != null }
      waitFor("privacy section collapsed") { node(automation, "保存排除名单") == null }
      reveal(automation, "模型配置，展开", forward = false)
      tap(automation, "模型配置，展开")
      waitFor("模型配置 收起") { node(automation, "模型配置，收起") != null }
      reveal(automation, "模型名")
      waitFor("model fields expanded") { automation.windows.flatMap { all(it.root) }.any { it.isEditable && it.isVisibleToUser } }
      screenshot(automation, "settings-dark.png")
      val modelField = automation.windows.flatMap { all(it.root) }.filter { it.isEditable && it.isVisibleToUser }.sortedBy { rect(it).top }.last()
      val modelRect = rect(modelField)
      gesture(automation, modelRect.centerX().toFloat(), modelRect.centerY().toFloat(), modelRect.centerX().toFloat(), modelRect.centerY().toFloat(), false)
      waitFor("settings keyboard") { automation.windows.any { it.type == android.view.accessibility.AccessibilityWindowInfo.TYPE_INPUT_METHOD } }
      SystemClock.sleep(700)
      val keyboardTop = imeTop(automation)
      val focusedField = automation.windows.flatMap { all(it.root) }.first { it.isEditable && it.isFocused }
      check(rect(focusedField).bottom <= keyboardTop) { "Settings field ${rect(focusedField)} covered by IME top=$keyboardTop" }
      val scroll = automation.windows.flatMap { all(it.root) }.firstOrNull { it.isScrollable }
      repeat(3) {
        if (node(automation, "保存模型配置")?.let { rect(it).bottom <= imeTop(automation) } != true) {
          scroll?.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD); SystemClock.sleep(350)
        }
      }
      waitFor("save reached with keyboard") { node(automation, "保存模型配置")?.let { rect(it).bottom <= imeTop(automation) } == true }
      check(rect(node(automation, "保存模型配置")!!).bottom <= imeTop(automation)) { "Save action covered by IME after scrolling" }
      screenshot(automation, "settings-keyboard.png")
      runOnMainSync { main.window.addFlags(WindowManager.LayoutParams.FLAG_SECURE) }
      val fixture = startActivitySync(Intent(targetContext, FixtureActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
      waitFor("ball") { node(automation, "AI 悬浮球，点击打开，拖动调整位置") != null }
      val ball = rect(node(automation, "AI 悬浮球，点击打开，拖动调整位置")!!)
      val density = targetContext.resources.displayMetrics.density
      check(ball.width() == (42 * density).toInt() && ball.height() == ball.width()) { "Ball size: $ball" }
      configure(true)
      waitFor("edge") { node(automation, "AI 侧边条，向内滑动打开，长按拖动") != null }
      val edge = rect(node(automation, "AI 侧边条，向内滑动打开，长按拖动")!!)
      check(edge.width() == (20 * density).toInt() && edge.height() == (68 * density).toInt()) { "Edge size: $edge" }
      SystemClock.sleep(500)
      gesture(automation, edge.centerX().toFloat(), edge.centerY().toFloat(), edge.centerX() - 60 * density, edge.centerY().toFloat(), false)
      waitFor("edge swipe opens chat") { node(automation, "收起") != null }
      // Dismiss via the visible UI action, then verify the long-press drag path.
      click(automation, "收起")
      waitFor("panel dismissed") { node(automation, "收起") == null }
      SystemClock.sleep(300)
      gesture(automation, edge.centerX().toFloat(), edge.centerY().toFloat(), edge.centerX().toFloat(), edge.centerY() + 50 * density, true)
      SystemClock.sleep(300)
      val dragged = rect(node(automation, "AI 侧边条，向内滑动打开，长按拖动")!!)
      check(dragged.top > edge.top + 30 * density) { "Long press did not move edge: $dragged" }
      configure(false); configure(true); SystemClock.sleep(300)
      waitFor("position restoration settles") { kotlin.math.abs(rect(node(automation, "AI 侧边条，向内滑动打开，长按拖动")!!).top - dragged.top) < 3 }
      configure(false)
      val input = findInput(fixture.window.decorView)!!
      fun focusInput() {
        runOnMainSync { input.requestFocus(); fixture.getSystemService(InputMethodManager::class.java).showSoftInput(input, InputMethodManager.SHOW_IMPLICIT) }
        waitFor("input anchor") { AgentAccessibilityService.snapshot.value.screen.focusedInput != null }
        waitFor("fixture keyboard") { automation.windows.any { it.type == android.view.accessibility.AccessibilityWindowInfo.TYPE_INPUT_METHOD } }
        SystemClock.sleep(700)
      }
      fun hideKeyboard() {
        runOnMainSync { fixture.getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(input.windowToken, 0) }
        waitFor("keyboard hidden") { automation.windows.none { it.type == android.view.accessibility.AccessibilityWindowInfo.TYPE_INPUT_METHOD } }
        waitFor("star hidden with keyboard") { node(automation, "AI 生成回复") == null }
      }
      focusInput()
      waitFor("first keyboard guide") { node(automation, "知道了") != null }
      screenshot(automation, "keyboard-guide.png")
      hideKeyboard(); focusInput()
      check(node(automation, "知道了") != null) { "Guide must repeat until acknowledged" }
      click(automation, "知道了")
      waitFor("guide acknowledged") { node(automation, "知道了") == null }
      check(uiPrefs.getBoolean("keyboard_intro_read", false))
      val star = rect(node(automation, "AI 生成回复")!!)
      check(star.width() == (40 * density).toInt() && star.height() == star.width()) { "Idle entry is not compact: $star" }
      SystemClock.sleep(250)
      screenshot(automation, "keyboard-star.png")
      hideKeyboard(); focusInput()
      check(node(automation, "知道了") == null) { "Acknowledged guide must stay hidden" }
      // Re-create the overlay owner to verify persistent state, then exercise AI-click acknowledgement.
      val previous = AgentAccessibilityService.connected
      uiPrefs.edit().putBoolean("keyboard_intro_read", false).commit()
      shell("settings put secure enabled_accessibility_services null")
      SystemClock.sleep(350)
      shell("settings put secure enabled_accessibility_services dev.agent.demo/dev.agent.runtime.AgentAccessibilityService")
      waitFor("fresh overlay owner") { AgentAccessibilityService.connected != null && AgentAccessibilityService.connected !== previous }
      focusInput()
      waitFor("guide before AI click") { node(automation, "知道了") != null }
      click(automation, "AI 生成回复")
      waitFor("AI click acknowledges guide") { node(automation, "知道了") == null && uiPrefs.getBoolean("keyboard_intro_read", false) }
      check(input.hasFocus()) { "Star stole native input focus" }
      runOnMainSync { AgentAccessibilityService.connected!!.showTestSuggestion() }
      waitFor("fill enabled") { control(node(automation, "填入"))?.isEnabled == true }
      val fill = rect(node(automation, "填入")!!)
      val inputBounds = rect(automation.windows.flatMap { all(it.root) }.first { it.isEditable && it.packageName == targetContext.packageName })
      fun replyBounds() = Rect().also { bounds -> automation.windows.first { all(it.root).any { n -> n.isVisibleToUser && n.contentDescription?.toString() == "填入" } }.getBoundsInScreen(bounds) }
      waitFor("wide reply layout") { replyBounds().width() >= targetContext.resources.displayMetrics.widthPixels - (20 * density).toInt() }
      val suggestionBounds = replyBounds()
      check(suggestionBounds.width() >= targetContext.resources.displayMetrics.widthPixels - (20 * density).toInt()) { "Reply bar does not span screen width: $suggestionBounds" }
      check(node(automation, "回复建议") == null) { "Redundant reply label remains" }
      check(!Rect.intersects(suggestionBounds, inputBounds) && fill.bottom <= imeTop(automation)) { "Suggestion overlaps input or keyboard: $suggestionBounds / $inputBounds" }
      check(input.hasFocus()) { "Overlay stole focus" }
      screenshot(automation, "suggestion-wide.png")
      val wrapped = "好呀，今晚一起吃饭！我下班后过去找你，我们可以先看看附近有什么好吃的，再一起选一家喜欢的餐厅。你有特别想吃的东西吗？如果没有的话，我也可以提前找几个地方，我们见面后再决定。"
      runOnMainSync { AgentAccessibilityService.connected!!.showTestSuggestion(wrapped) }
      waitFor("wrapped reply height") { replyBounds().height() > suggestionBounds.height() && node(automation, wrapped) != null }
      check(replyBounds().height() <= (112 * density).toInt()) { "Reply exceeds compact height cap" }
      check(rect(node(automation, "收起建议")!!).bottom <= imeTop(automation)) { "Wrapped action obscured by IME" }
      SystemClock.sleep(250); screenshot(automation, "suggestion-wide-wrapped.png")
      runOnMainSync { AgentAccessibilityService.connected!!.showTestSuggestion() }
      waitFor("short reply restored") { node(automation, "好呀，今晚一起吃饭！") != null && replyBounds().height() == suggestionBounds.height() }
      click(automation, "填入")
      waitFor("SetText exact draft") { input.text.toString() == "好呀，今晚一起吃饭！" }
      waitForIdleSync()
      runOnMainSync { AgentAccessibilityService.connected!!.showTestSuggestion(); input.setText("修改草稿") }
      waitFor("stale suggestion cleared") { node(automation, "填入") == null }
      val mascot = rect(node(automation, "AI 悬浮球，点击打开，拖动调整位置")!!)
      gesture(automation, mascot.centerX().toFloat(), mascot.centerY().toFloat(), mascot.centerX().toFloat(), mascot.centerY().toFloat(), false)
      waitFor("chat panel") { node(automation, "收起") != null }
      SystemClock.sleep(700)
      fun chatBounds(): Rect = Rect().also { bounds ->
        automation.windows.first { all(it.root).any { n -> n.contentDescription?.toString() == "拖动聊天小窗" } }.getBoundsInScreen(bounds)
      }
      val initialPanel = chatBounds()
      check(initialPanel.width() == (304 * density).toInt() && initialPanel.height() == (390 * density).toInt()) { "Chat must be a small window: $initialPanel" }
      val handle = rect(node(automation, "拖动聊天小窗")!!)
      gesture(automation, handle.centerX().toFloat(), handle.centerY().toFloat(), handle.centerX() + 30 * density, handle.centerY() + 30 * density, false)
      SystemClock.sleep(400)
      val movedPanel = chatBounds()
      check(movedPanel.left > initialPanel.left + 15 * density && movedPanel.top > initialPanel.top + 15 * density) { "Chat drag failed: $initialPanel -> $movedPanel" }
      screenshot(automation, "chat-floating.png")
      click(automation, "收起")
      waitFor("chat collapsed after drag") { node(automation, "收起") == null }
      waitFor("mascot restored after collapse") { node(automation, "AI 悬浮球，点击打开，拖动调整位置") != null }
      val reopenedDog = rect(node(automation, "AI 悬浮球，点击打开，拖动调整位置")!!)
      gesture(automation, reopenedDog.centerX().toFloat(), reopenedDog.centerY().toFloat(), reopenedDog.centerX().toFloat(), reopenedDog.centerY().toFloat(), false)
      waitFor("chat position restored") { node(automation, "收起") != null && kotlin.math.abs(chatBounds().left - movedPanel.left) < 3 && kotlin.math.abs(chatBounds().top - movedPanel.top) < 3 }
      SystemClock.sleep(500)
      waitFor("resize handle visible") { node(automation, "调整小窗大小") != null }
      val resizeHandle = rect(node(automation, "调整小窗大小")!!)
      val beforeResize = chatBounds()
      gesture(automation, resizeHandle.centerX().toFloat(), resizeHandle.centerY().toFloat(),
        resizeHandle.centerX() - 35 * density, resizeHandle.centerY() - 45 * density, false)
      waitFor("resize dimensions changed") { chatBounds().let { it.width() < beforeResize.width() - 10 * density && it.height() < beforeResize.height() - 10 * density } }
      waitForIdleSync()
      SystemClock.sleep(500)
      val resized = chatBounds()
      screenshot(automation, "chat-resized.png")
      click(automation, "收起")
      waitFor("resized panel closed") { node(automation, "收起") == null }
      waitFor("dog ready for tap") { node(automation, "AI 悬浮球，点击打开，拖动调整位置") != null }
      tap(automation, "AI 悬浮球，点击打开，拖动调整位置")
      waitFor("resized panel reopened") { node(automation, "收起") != null }
      SystemClock.sleep(700)
      val restoredSize = chatBounds()
      check(kotlin.math.abs(restoredSize.width() - resized.width()) < 3 && kotlin.math.abs(restoredSize.height() - resized.height()) < 3) { "Resized dimensions changed: $resized -> $restoredSize" }
      SystemClock.sleep(500)
      val chatInput = automation.windows.filter { it.type == android.view.accessibility.AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY }.flatMap { all(it.root) }.first { it.isEditable }
      val chatRect = rect(chatInput)
      gesture(automation, chatRect.centerX().toFloat(), chatRect.centerY().toFloat(), chatRect.centerX().toFloat(), chatRect.centerY().toFloat(), false)
      waitFor("chat keyboard") { automation.windows.any { it.type == android.view.accessibility.AccessibilityWindowInfo.TYPE_INPUT_METHOD } }
      val args = Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, "本地键盘验证") }
      check(chatInput.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args))
      SystemClock.sleep(800)
      screenshot(automation, "chat-floating-keyboard.png")
      check(rect(node(automation, "发送问题")!!).bottom <= imeTop(automation)) { "Chat send action covered by IME: ${rect(node(automation, "发送问题")!!)} / ${imeTop(automation)}" }
      check(!settings.options().cloudAllowed) { "Offline chat test must not enable cloud" }
      click(automation, "发送问题")
      val uploadGuidance = "请在设置 → 隐私与应用排除开启「允许手动请求上传上下文」。"
      waitFor("exact offline upload guidance") { node(automation, uploadGuidance) != null }
      check(node(automation, "下条附当前页，发送后自动关闭；点按改为仅文字") == null) { "Per-message attachment switch must not return" }
      screenshot(automation, "chat-auto-page-offline.png")
      waitFor("copy available") { node(automation, "复制回复") != null }
      click(automation, "复制回复")
      val copied = targetContext.getSystemService(android.content.ClipboardManager::class.java).primaryClip?.getItemAt(0)?.text?.toString()
      check(!copied.isNullOrBlank() && node(automation, copied) != null) { "Copy did not match displayed reply" }
      // Dedicated local fixture only: port 1 never reaches an external provider. A network
      // error after approval demonstrates that capture/authorization advanced to the transport.
      val originalProvider = settings.provider()
      val originalOptions = settings.options()
      val consent = ChatScreenConsentStore(targetContext)
      val localProvider = ProviderConfig("https://127.0.0.1:1/v1", "fixture-dummy", "fixture-text")
      fun sendFixtureQuestion(text: String) {
        val editor = automation.windows.filter { it.type == android.view.accessibility.AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY }
          .flatMap { all(it.root) }.first { it.isEditable }
        check(editor.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,
          Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text) }))
        click(automation, "发送问题")
        SystemClock.sleep(250)
      }
      fun waitLocalTransport() = waitFor("local-only model transport reached") {
        node(automation, "模型网络请求失败，请检查网络与地址") != null
      }
      try {
        runOnMainSync {
          consent.revokeAll(); consent.enabled = true
          settings.saveOptions(originalOptions.copy(cloudAllowed = true, screenshots = false))
          settings.saveProvider(localProvider)
          AgentAccessibilityService.connected!!.reloadSettings()
        }
        sendFixtureQuestion("缺少视觉配置也可以文字聊天")
        waitLocalTransport()
        check(node(automation, "允许此应用") == null)
        check(consent.grants().isEmpty())
        runOnMainSync {
          settings.saveProvider(localProvider.copy(visionEnabled = true, visionModel = "fixture-vision"))
          AgentAccessibilityService.connected!!.reloadSettings()
        }
        sendFixtureQuestion("首次只选择文字")
        waitFor("first app screen permission") { node(automation, "允许此应用") != null }
        screenshot(automation, "chat-auto-page-permission.png")
        click(automation, "此应用仅文字")
        waitLocalTransport()
        check(consent.grants().isEmpty())
        sendFixtureQuestion("记住此应用只发文字")
        waitLocalTransport()
        check(node(automation, "允许此应用") == null)
        runOnMainSync { consent.revokeAll(); AgentAccessibilityService.connected!!.reloadSettings() }
        sendFixtureQuestion("授权后自动附当前页")
        waitFor("permission appears after revocation") { node(automation, "允许此应用") != null }
        click(automation, "允许此应用")
        waitLocalTransport()
        check(consent.grants().size == 1)
        sendFixtureQuestion("第二次发送不应再询问")
        waitLocalTransport()
        check(node(automation, "允许此应用") == null)
        screenshot(automation, "chat-auto-page-local-transport.png")
      } finally {
        runOnMainSync {
          settings.saveProvider(originalProvider)
          settings.saveOptions(originalOptions)
          consent.revokeAll(); consent.enabled = true
          AgentAccessibilityService.connected?.reloadSettings()
        }
      }
      click(automation, "收起")
      waitFor("chat closed") { node(automation, "收起") == null }
      fixture.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
      waitFor("rotated entry restored and onscreen") {
        val entry = node(automation, "AI 悬浮球，点击打开，拖动调整位置")
        val display = automation.takeScreenshot()
        if (entry == null || display == null) { display?.recycle(); false } else {
          val rotated = rect(entry)
          val ready = display.width > display.height && rotated.width() > 0 &&
            rotated.left >= 0 && rotated.right <= display.width && rotated.bottom <= display.height
          display.recycle(); ready
        }
      }
      fixture.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
      waitFor("portrait restored") { val shot = automation.takeScreenshot()!!; val portrait = shot.height > shot.width; shot.recycle(); portrait }
      // Exercise repeated real docked keyboard show/hide, measuring the event-to-first-frame path.
      val perfFixture = startActivitySync(Intent(targetContext, FixtureActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
      val perfInput = findInput(perfFixture.window.decorView)!!
      val timings = mutableListOf<String>()
      shell("dumpsys gfxinfo dev.agent.demo reset")
      for (i in 1..5) {
        val previousAppearance = AgentAccessibilityService.connected!!.inputOverlayPerformance().appearanceCount
        runOnMainSync { perfInput.requestFocus(); perfFixture.getSystemService(InputMethodManager::class.java).showSoftInput(perfInput, InputMethodManager.SHOW_IMPLICIT) }
        waitFor("warm star shown $i") { node(automation, "AI 生成回复") != null && AgentAccessibilityService.connected!!.inputOverlayPerformance().let { it.appearanceCount > previousAppearance && it.drawnAppearance == it.appearanceCount && it.showLatencyMs >= 0 } }
        SystemClock.sleep(150)
        val shown = AgentAccessibilityService.connected!!.inputOverlayPerformance()
        val startHide = SystemClock.elapsedRealtime()
        runOnMainSync { perfFixture.getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(perfInput.windowToken, 0) }
        waitFor("immediate helper hide $i") { node(automation, "AI 生成回复") == null }
        val hideMs = SystemClock.elapsedRealtime() - startHide
        timings += "${shown.showLatencyMs}/${hideMs}"
        waitFor("IME removed $i") { automation.windows.none { it.type == android.view.accessibility.AccessibilityWindowInfo.TYPE_INPUT_METHOD } }
        SystemClock.sleep(150)
      }
      File(targetContext.getExternalFilesDir(null), "warm-ime-gfxinfo.txt").writeText(shell("dumpsys gfxinfo dev.agent.demo"))
      // A test-only native hierarchy: every tiny node is visible and precedes the editor.
      // This proves focus/action lookup is independent of the bounded context scan.
      val contentRoot = perfFixture.findViewById<ViewGroup>(android.R.id.content)
      val originalContent = contentRoot.getChildAt(0)
      lateinit var deepInput: EditText
      runOnMainSync {
        contentRoot.removeView(originalContent)
        val column = android.widget.LinearLayout(perfFixture).apply {
          orientation = android.widget.LinearLayout.VERTICAL
          setPadding(0, (40 * density).toInt(), 0, 0) // Keep every tiny node below the status bar.
        }
        val grid = android.widget.FrameLayout(perfFixture).apply { importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO }
        repeat(420) { i ->
          grid.addView(android.widget.TextView(perfFixture).apply {
            text = "n$i"; contentDescription = "scan-cap-node-$i"; textSize = 1f
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
          }, android.widget.FrameLayout.LayoutParams(6, 6).apply { leftMargin = i % 21 * 6; topMargin = i / 21 * 6 })
        }
        column.addView(grid, android.widget.LinearLayout.LayoutParams(126, 120))
        deepInput = EditText(perfFixture).apply { id = View.generateViewId(); hint = "long-tree editor"; setText("原始草稿") }
        column.addView(deepInput)
        contentRoot.addView(column)
        deepInput.requestFocus()
        perfFixture.getSystemService(InputMethodManager::class.java).showSoftInput(deepInput, InputMethodManager.SHOW_IMPLICIT)
      }
      try {
        waitFor("420 visible nodes precede focused editor") {
          val nodes = automation.windows.filter { it.type == android.view.accessibility.AccessibilityWindowInfo.TYPE_APPLICATION }.flatMap { all(it.root) }
          val editor = nodes.indexOfFirst { it.isEditable && it.isFocused }
          editor >= 0 && nodes.take(editor).count { it.isVisibleToUser && it.contentDescription?.startsWith("scan-cap-node-") == true } == 420
        }
        waitFor("long-tree input anchor") { AgentAccessibilityService.snapshot.value.screen.focusedInput != null && node(automation, "AI 生成回复") != null }
        runOnMainSync { AgentAccessibilityService.connected!!.showTestSuggestion("长树精确填入，保留标点！") }
        waitFor("long-tree fill enabled") { control(node(automation, "填入"))?.isEnabled == true }
        click(automation, "填入")
        waitFor("long-tree exact SetText") { deepInput.text.toString() == "长树精确填入，保留标点！" }
        screenshot(automation, "long-tree-exact-fill.png")
      } finally {
        runOnMainSync {
          perfFixture.getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(deepInput.windowToken, 0)
          contentRoot.removeAllViews(); contentRoot.addView(originalContent)
        }
      }
      waitFor("long-tree keyboard removed") { automation.windows.none { it.type == android.view.accessibility.AccessibilityWindowInfo.TYPE_INPUT_METHOD } }
      if (uiOnly) {
        result.putString("timings_show_frame_hide_observed_ms", timings.joinToString(","))
        result.putString("result", "PASS: UI only; custom icon normalization/transparency/invalid retention/default restore; collapsible settings/IME; compact star/guide; exact SetText/stale clearing; 304x390dp panel; drag/position; resize/persistence; copy; automatic-on-send app/provider consent; vision-missing text fallback; deny remembered; allow remembered; local-only transport; 420-node focus/exact SetText; rotation; 5 warm IME cycles. App-launch cases intentionally excluded.")
        result.putString("keyboard_mode", if (dockedKeyboard) "full docked QA IME" else "original IME")
        return
      }
      fun openChat() {
        waitFor("dog for app command") { node(automation, "AI 悬浮球，点击打开，拖动调整位置") != null }
        tap(automation, "AI 悬浮球，点击打开，拖动调整位置")
        waitFor("command chat") { node(automation, "发送问题") != null }
      }
      fun command(text: String) {
        val field = automation.windows.filter { it.type == android.view.accessibility.AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY }.flatMap { all(it.root) }.first { it.isEditable && it.isVisibleToUser }
        check(field.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text) }))
        waitFor("command send enabled") { control(node(automation, "发送问题"))?.isEnabled == true }
        click(automation, "发送问题")
      }
      openChat(); command("打开不存在的测试应用xyz")
      waitFor("missing app result") { automation.windows.flatMap { all(it.root) }.any { it.text?.toString()?.startsWith("没有找到可启动的") == true } }
      command("打开设置")
      waitFor("blocked app result") { node(automation, "此应用在排除名单中，禁止打开") != null }
      check(automation.windows.none { it.root?.packageName?.toString() == "com.android.settings" }) { "Excluded app was launched" }
      command("打开Chrome")
      waitFor("Chrome opened and verified") { AgentAccessibilityService.snapshot.value.status == "已打开 Chrome" }
      check(automation.windows.any { it.type == android.view.accessibility.AccessibilityWindowInfo.TYPE_APPLICATION && it.root?.packageName?.toString() == "com.android.chrome" })
      startActivitySync(Intent(targetContext, FixtureActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
      openChat(); command("打开com.android")
      waitFor("partial app chooser") { node(automation, "请选择要打开的应用：") != null && node(automation, "Chrome") != null }
      screenshot(automation, "app-launch-picker.png")
      click(automation, "Chrome")
      waitFor("chooser launch verified") { node(automation, "发送问题") == null && AgentAccessibilityService.snapshot.value.status == "已打开 Chrome" }
      result.putString("timings_show_frame_hide_observed_ms", timings.joinToString(","))
      result.putString("layout_updates", AgentAccessibilityService.connected!!.inputOverlayPerformance().layoutUpdates.toString())
      result.putString("result", "PASS: custom icon normalize/invalid replacement retention/default restore; compact star; guide repeats/until acknowledgement; AI-click acknowledgement; nonfocusable suggestion; exact SetText/stale clearing; 304x390dp light chat; drag/position restore; corner resize/persistence; copy; collapsible settings/chat keyboard; entry modes/rotation; full-width reply; 5 warm IME cycles; missing/excluded app handling; real Chrome and app-picker launch verified")
      result.putString("keyboard_mode", if (dockedKeyboard) "full docked QA IME" else "original IME")
    } catch (e: Throwable) {
      resultCode = 1; result.putString("failure", e.stackTraceToString())
      result.putString("screen_state", AgentAccessibilityService.snapshot.value.screen.toString())
      result.putString("overlay_perf", AgentAccessibilityService.connected?.inputOverlayPerformance().toString())
      screenshot(automation, "qa-failure.png")
    }
    finally {
      if (originalIme != null && Regex("[a-zA-Z0-9_.$/]+").matches(originalIme)) shell("ime set $originalIme")
      finish(resultCode, result)
    }
  }
  private fun reveal(a: UiAutomation, label: String, forward: Boolean = true) {
    repeat(10) {
      if (node(a, label) != null) return
      val scroll = a.windows.filter { it.type == android.view.accessibility.AccessibilityWindowInfo.TYPE_APPLICATION }
        .flatMap { all(it.root) }.firstOrNull { it.isScrollable && it.isVisibleToUser }
      check(scroll?.performAction(if (forward) AccessibilityNodeInfo.ACTION_SCROLL_FORWARD else AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD) == true) { "Cannot reveal $label" }
      SystemClock.sleep(250)
    }
    error("Could not reveal $label after scrolling")
  }
  private fun waitFor(label: String, predicate: () -> Boolean) {
    val end = SystemClock.uptimeMillis() + 8000
    while (SystemClock.uptimeMillis() < end) { if (predicate()) return; SystemClock.sleep(20) }
    error("Timed out: $label")
  }
  private fun all(root: AccessibilityNodeInfo?): List<AccessibilityNodeInfo> = if (root == null) emptyList() else listOf(root) + (0 until root.childCount).flatMap { all(root.getChild(it)) }
  private fun node(a: UiAutomation, label: String) = a.windows.flatMap { all(it.root) }.firstOrNull { it.isVisibleToUser && (it.text?.toString() == label || it.contentDescription?.toString() == label) }
  private fun control(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
    var current = node
    while (current != null && !current.isClickable) current = current.parent
    return current
  }
  private fun tap(a: UiAutomation, label: String) {
    val bounds = rect(checkNotNull(node(a, label)))
    gesture(a, bounds.centerX().toFloat(), bounds.centerY().toFloat(), bounds.centerX().toFloat(), bounds.centerY().toFloat(), false)
  }
  private fun click(a: UiAutomation, label: String) { check(control(node(a, label))?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true) { "Cannot click $label" } }
  private fun imeTop(a: UiAutomation): Int = Rect().also { a.windows.first { it.type == android.view.accessibility.AccessibilityWindowInfo.TYPE_INPUT_METHOD }.getBoundsInScreen(it) }.top
  private fun rect(n: AccessibilityNodeInfo) = Rect().also(n::getBoundsInScreen)
  private fun findInput(v: View): EditText? = if (v is EditText) v else if (v is ViewGroup) (0 until v.childCount).firstNotNullOfOrNull { findInput(v.getChildAt(it)) } else null
  private fun screenshot(a: UiAutomation, name: String) {
    val bitmap = a.takeScreenshot() ?: error("No screenshot")
    File(targetContext.getExternalFilesDir(null), name).outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }; bitmap.recycle()
  }
  private fun gesture(a: UiAutomation, x: Float, y: Float, endX: Float, endY: Float, long: Boolean) {
    val start = SystemClock.uptimeMillis()
    fun event(action: Int, px: Float, py: Float) { val e = MotionEvent.obtain(start, SystemClock.uptimeMillis(), action, px, py, 0); e.source = InputDevice.SOURCE_TOUCHSCREEN; check(a.injectInputEvent(e, true)); e.recycle() }
    event(MotionEvent.ACTION_DOWN, x, y); if (long) SystemClock.sleep(450)
    for (i in 1..8) { event(MotionEvent.ACTION_MOVE, x + (endX - x) * i / 8, y + (endY - y) * i / 8); SystemClock.sleep(25) }
    event(MotionEvent.ACTION_UP, endX, endY)
  }
}
