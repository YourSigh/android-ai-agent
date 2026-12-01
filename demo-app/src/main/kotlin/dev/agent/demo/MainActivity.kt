package dev.agent.demo

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import dev.agent.overlay.*
import dev.agent.providers.ProviderConfig
import dev.agent.runtime.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// An accepted local image write finishes even if the settings activity rotates.
private val iconWriteScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
private val iconWritesBusy = MutableStateFlow(false)
private val iconUpdates = MutableStateFlow(0)
private val DashboardAccent = Brush.horizontalGradient(listOf(Color(0xFF315BEE), Color(0xFF6741E8), Color(0xFF974CF3)))

class MainActivity : ComponentActivity() {
  private var resumeVersion by mutableIntStateOf(0)
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window, false)
    window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
    androidx.core.view.WindowCompat.getInsetsController(window, window.decorView).apply {
      isAppearanceLightStatusBars = true
      isAppearanceLightNavigationBars = true
    }
    setContent { AgentTheme { SettingsPage(resumeVersion) } }
  }
  override fun onResume() { super.onResume(); resumeVersion++ }

  @Composable private fun SettingsPage(version: Int) {
    val settings = remember { RuntimeSettings(this) }
    val screenConsent = remember { ChatScreenConsentStore(this) }
    var chatAutoPage by remember { mutableStateOf(screenConsent.enabled) }
    val initial = remember { settings.provider() }
    var url by rememberSaveable { mutableStateOf(initial.baseUrl) }
    // Secrets are deliberately not copied into saved instance state.
    var key by remember { mutableStateOf(initial.apiKey) }
    var model by rememberSaveable { mutableStateOf(initial.model) }
    var visionModel by rememberSaveable { mutableStateOf(initial.visionModel) }
    var visionEnabled by rememberSaveable { mutableStateOf(initial.visionEnabled) }
    var options by remember { mutableStateOf(settings.options()) }
    var blocked by rememberSaveable { mutableStateOf(options.blockedPackages.joinToString("\n")) }
    var notice by rememberSaveable { mutableStateOf("") }
    var noticeError by remember { mutableStateOf(false) }
    var modelExpanded by rememberSaveable { mutableStateOf(false) }
    var privacyExpanded by rememberSaveable { mutableStateOf(false) }
    var captureExpanded by rememberSaveable { mutableStateOf(false) }
    var devExpanded by rememberSaveable { mutableStateOf(false) }
    var showDebug by rememberSaveable { mutableStateOf(false) }
    val iconVersion by iconUpdates.collectAsState()
    val iconBusy by iconWritesBusy.collectAsState()
    val scope = rememberCoroutineScope()
    val runtime by AgentAccessibilityService.snapshot.collectAsState()
    val enabled by AgentAccessibilityService.enabled.collectAsState()
    val serviceEnabled = remember(version, enabled) {
      Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
        .orEmpty().contains("$packageName/dev.agent.runtime.AgentAccessibilityService")
    }
    val customIcon by produceState<ImageBitmap?>(null, iconVersion, version) {
      value = withContext(Dispatchers.IO) {
        runCatching { settings.loadFloatingIcon()?.asImageBitmap() }.getOrNull()
      }
    }
    fun notifyUser(text: String, error: Boolean = false) { notice = text; noticeError = error }
    fun saveOptions(value: RuntimeOptions) {
      options = value
      settings.saveOptions(value)
      AgentAccessibilityService.connected?.reloadSettings()
    }
    fun writeIcon(success: String, error: String, change: () -> Unit) {
      if (!iconWritesBusy.compareAndSet(false, true)) return
      val pending = iconWriteScope.async {
        try {
          runCatching(change).also { result ->
            if (result.isSuccess) withContext(Dispatchers.Main.immediate) {
              iconUpdates.update { it + 1 }
              AgentAccessibilityService.connected?.reloadFloatingIcon()
            }
          }
        } finally { iconWritesBusy.value = false }
      }
      scope.launch {
        pending.await().onSuccess { notifyUser(success) }.onFailure { notifyUser(it.message ?: error, true) }
      }
    }
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
      if (uri != null) writeIcon("悬浮图标已更换", "图片读取失败，请换一张重试") { settings.setFloatingIcon(uri) }
    }
    Scaffold(containerColor = AgentPalette.Background) { padding ->
      Column(
        Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState())
          .padding(horizontal = 20.dp).padding(top = 14.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
      ) {
        Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
          Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("AI 助手", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold, color = AgentPalette.Text)
            Text("在你需要的时候，随手唤起", style = MaterialTheme.typography.bodyMedium, color = AgentPalette.Muted)
          }
          Box(Modifier.size(48.dp).background(AgentPalette.Purple.copy(alpha = .09f), RoundedCornerShape(16.dp)), contentAlignment = Alignment.Center) {
            Glyph(AgentGlyph.SPARKLES, Modifier.size(26.dp), AgentPalette.Purple)
          }
        }

        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(DashboardAccent).padding(22.dp),
          verticalArrangement = Arrangement.spacedBy(16.dp)) {
          Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                Box(Modifier.size(6.dp).background(Color.White.copy(alpha = .9f), CircleShape))
                Text(if (runtime.observing) "运行中" else if (enabled) "准备就绪" else "从这里开始", color = Color.White.copy(alpha = .85f), style = MaterialTheme.typography.labelMedium)
              }
              Text(if (runtime.observing) "助手已开启" else if (enabled) "需要时，点一下" else "开启你的 AI 助手", color = Color.White,
                style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            }
            Box(Modifier.size(55.dp).background(Color.White.copy(alpha = .15f), CircleShape), contentAlignment = Alignment.Center) {
              Canvas(Modifier.fillMaxSize()) {
                val points = listOf(.20f to .28f, .76f to .18f, .86f to .57f, .70f to .82f, .22f to .74f)
                points.forEachIndexed { index, point ->
                  drawCircle(Color.White.copy(alpha = if (index == 1) .75f else .5f), 1.dp.toPx(),
                    Offset(size.width * point.first, size.height * point.second))
                }
              }
              Glyph(AgentGlyph.SPARKLES, Modifier.size(26.dp), Color.White)
            }
          }
          Text(if (!serviceEnabled) "先开启无障碍服务，让助手可以在其他应用显示悬浮窗和键盘星标。" else if (!enabled) "无障碍已开启，但助手尚未连上。如果一直停在这里，可点下方检查无障碍设置，重新打开 AI 输入助手服务。" else if (runtime.observing) "点悬浮入口可聊天；到其他应用点普通输入框，键盘弹出时会显示 AI 星标，不用先开对话。" else "无障碍已连接。还要点下方「启动助手」，悬浮入口和键盘星标才会出现。",
            color = Color.White.copy(alpha = .88f), style = MaterialTheme.typography.bodyMedium)
          Button(onClick = {
            when {
              runtime.observing -> { AgentAccessibilityService.connected?.stopObserver(); settings.observerEnabled = false }
              !enabled -> startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
              else -> AgentAccessibilityService.connected?.startObserver() ?: notifyUser("服务尚未连接，请检查无障碍设置", true)
            }
          }, modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp), shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color(0xFF5141C8))) {
            Text(if (runtime.observing) "暂停助手" else if (enabled) "启动助手" else if (serviceEnabled) "检查无障碍设置" else "打开无障碍设置", fontWeight = FontWeight.SemiBold)
          }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
          Glyph(AgentGlyph.SHIELD, Modifier.size(17.dp), if (enabled) AgentPalette.Green else AgentPalette.Muted)
          Spacer(Modifier.width(7.dp))
          Text(if (enabled) "无障碍服务已连接" else if (serviceEnabled) "服务连接中" else "无障碍服务未开启", style = MaterialTheme.typography.bodySmall, color = AgentPalette.Muted, modifier = Modifier.weight(1f))
          if (enabled) TextButton(onClick = { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }, contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)) { Text("管理权限", style = MaterialTheme.typography.labelMedium) }
        }
        if (notice.isNotEmpty()) Surface(color = if (noticeError) MaterialTheme.colorScheme.errorContainer else AgentPalette.Purple.copy(alpha = .08f), shape = RoundedCornerShape(14.dp)) {
          Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(notice, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = if (noticeError) MaterialTheme.colorScheme.onErrorContainer else AgentPalette.Text)
            IconButton(onClick = { notice = "" }) { Glyph(AgentGlyph.CLOSE, Modifier.size(16.dp).semantics { contentDescription = "关闭提示" }, AgentPalette.Muted) }
          }
        }

        SettingsCard("悬浮入口") {
          Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            EntryChoice("悬浮球", AgentGlyph.BUBBLE, !options.edgeEntry, Modifier.weight(1f)) { saveOptions(options.copy(edgeEntry = false)) }
            EntryChoice("侧边条", AgentGlyph.EDGE, options.edgeEntry, Modifier.weight(1f)) { saveOptions(options.copy(edgeEntry = true)) }
          }
          Text(if (options.edgeEntry) "向内滑动唤起助手，长按可调整位置。" else "轻点打开助手，拖动后自动贴边。", style = MaterialTheme.typography.bodySmall, color = AgentPalette.Muted)
          HorizontalDivider(color = AgentPalette.Line)
          Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(58.dp).clip(RoundedCornerShape(18.dp)).background(AgentPalette.Purple.copy(alpha = .06f)), contentAlignment = Alignment.Center) {
              if (customIcon != null) Image(customIcon!!, "当前悬浮图标", Modifier.fillMaxSize().padding(5.dp), contentScale = ContentScale.Fit)
              else Image(painterResource(dev.agent.androidoverlay.R.drawable.agent_floating_star), "默认星形图标", Modifier.fillMaxSize().padding(5.dp), contentScale = ContentScale.Fit)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
              Text("悬浮图标", style = MaterialTheme.typography.titleSmall)
              Text(if (customIcon != null) "已使用自选图片" else "默认星形图标，也可以换成喜欢的图片", style = MaterialTheme.typography.bodySmall, color = AgentPalette.Muted)
            }
          }
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = { photoPicker.launch("image/*") }, enabled = !iconBusy, shape = RoundedCornerShape(12.dp)) { Text(if (iconBusy) "处理图片中…" else "更换图片") }
            TextButton(onClick = {
              writeIcon("已恢复默认图标", "恢复默认图标失败，请重试") { settings.clearFloatingIcon() }
            }, enabled = !iconBusy && customIcon != null) { Text("恢复默认") }
          }
        }

        Text("偏好设置", modifier = Modifier.padding(start = 4.dp, top = 4.dp), style = MaterialTheme.typography.labelLarge, color = AgentPalette.Muted)
        ExpandableSettingsCard("模型配置", if (model.isBlank()) "连接你的模型服务" else model, AgentGlyph.SPARKLES, modelExpanded, { modelExpanded = !modelExpanded }) {
          Text("兼容 OpenAI Chat Completions API。", style = MaterialTheme.typography.bodySmall, color = AgentPalette.Muted)
          OutlinedTextField(url, { url = it }, label = { Text("模型 URL") }, placeholder = { Text("https://…/v1") }, modifier = keyboardAwareField(), singleLine = true)
          OutlinedTextField(key, { key = it }, label = { Text("API Key") }, visualTransformation = PasswordVisualTransformation(), modifier = keyboardAwareField(), singleLine = true)
          OutlinedTextField(model, { model = it }, label = { Text("模型名") }, modifier = keyboardAwareField(), singleLine = true)
          SettingToggle("启用视觉模型", "聊天随问识屏与局部识别使用；只有你发问或点击识别才请求模型", visionEnabled) { visionEnabled = it }
          if (visionEnabled) OutlinedTextField(visionModel, { visionModel = it }, label = { Text("视觉模型名（须支持图片）") }, modifier = keyboardAwareField(), singleLine = true)
          Button(onClick = {
            runCatching { settings.saveProvider(ProviderConfig(url, key, model, visionModel, visionEnabled)) }
              .onSuccess { AgentAccessibilityService.connected?.reloadSettings(); notifyUser("模型配置已保存") }
              .onFailure { notifyUser(it.message ?: "保存失败", true) }
          }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) { Text("保存模型配置") }
          Text("API Key 在本机加密保存。URL 支持 /v1 或完整 /chat/completions 地址。", style = MaterialTheme.typography.bodySmall, color = AgentPalette.Muted)
          if (notice.isNotEmpty()) Text(notice, style = MaterialTheme.typography.bodySmall, color = if (noticeError) MaterialTheme.colorScheme.error else AgentPalette.Purple)
        }
        ExpandableSettingsCard("隐私与应用排除", "上下文上传 · 敏感应用保护", AgentGlyph.SHIELD, privacyExpanded, { privacyExpanded = !privacyExpanded }) {
          SettingToggle("允许手动请求上传上下文", "点击星星时发送附近文字；聊天随问识屏会在应用首次授权后，随你的问题发送当前页。不会因键盘打开或页面变化自动上传。", options.cloudAllowed) { saveOptions(options.copy(cloudAllowed = it)) }
          SettingToggle("聊天随问识屏", "每个应用和模型服务首次需授权；授权后发送问题即可识屏，不用逐条切换。关闭后只发文字。", chatAutoPage) {
            chatAutoPage = it; screenConsent.enabled = it
            AgentAccessibilityService.connected?.reloadSettings()
          }
          TextButton(onClick = {
            screenConsent.revokeAll()
            AgentAccessibilityService.connected?.reloadSettings()
            notifyUser("已撤销所有聊天识屏授权；下次在对应应用发问会重新确认")
          }) { Text("撤销所有聊天识屏授权") }
          HorizontalDivider(color = AgentPalette.Line)
          Text("应用排除名单", style = MaterialTheme.typography.titleSmall)
          Text("每行一个包名。排除后停止观察、上传与操作；建议加入支付、银行等敏感应用。", style = MaterialTheme.typography.bodySmall, color = AgentPalette.Muted)
          OutlinedTextField(blocked, { blocked = it }, label = { Text("排除的包名") }, modifier = keyboardAwareField(), minLines = 3, maxLines = 6)
          OutlinedButton(onClick = {
            saveOptions(options.copy(blockedPackages = blocked.lines().map { it.trim() }.filter { it.isNotEmpty() }.toSet()))
            notifyUser("排除名单已保存")
          }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) { Text("保存排除名单") }
          if (notice == "排除名单已保存") Text(notice, style = MaterialTheme.typography.bodySmall, color = AgentPalette.Purple)
        }
        ExpandableSettingsCard("感知与输入", "本地截图 · 输入行为", AgentGlyph.EYE, captureExpanded, { captureExpanded = !captureExpanded }) {
          SettingToggle("本地截图与局部变化检测", "页面事件触发，最多每秒采样一次；截图仅保存在内存。", options.screenshots) { saveOptions(options.copy(screenshots = it)) }
          Text("本地截图开关仅用于局部变化检测。聊天随问识屏由隐私设置与对应应用授权单独控制，只有你发送问题时才上传。", style = MaterialTheme.typography.bodySmall, color = AgentPalette.Muted)
          HorizontalDivider(color = AgentPalette.Line)
          Text("输入助手状态", style = MaterialTheme.typography.titleSmall)
          Text("观察服务：${if (runtime.observing) "运行中" else "未启动"} · 系统键盘：${if (runtime.keyboardVisible) "已检测" else "未检测"}", style = MaterialTheme.typography.bodySmall, color = AgentPalette.Muted)
          Text("最近可读应用：${runtime.screen.packageName ?: "尚未识别"}", style = MaterialTheme.typography.bodySmall, color = AgentPalette.Muted)
          Text("最近输入框：${if (runtime.screen.focusedInput != null) "已识别" else "未识别"} · 可读页面节点：${runtime.screen.visibleNodes.size}", style = MaterialTheme.typography.bodySmall, color = AgentPalette.Muted)
          Text("小星星需要键盘可见、识别到非密码输入框、且未打开聊天小窗。未识别输入框不等于模型配置有问题；部分应用或输入法需单独适配。", style = MaterialTheme.typography.bodySmall, color = AgentPalette.Muted)
          Text("“最近”是此前页面检测结果，进入设置后可能保留旧值，不代表设置页或当前输入框。", style = MaterialTheme.typography.bodySmall, color = AgentPalette.Muted)
          Text("点击填入会替换当前输入框草稿，但不会点击发送。密码字段自动跳过。", style = MaterialTheme.typography.bodySmall, color = AgentPalette.Muted)
          Text("悬浮入口由无障碍服务提供，无需额外申请悬浮窗权限。", style = MaterialTheme.typography.bodySmall, color = AgentPalette.Muted)
        }
        ExpandableSettingsCard("开发与验证", "调试工具与本地演示", AgentGlyph.GEAR, devExpanded, { devExpanded = !devExpanded }) {
          SettingToggle("显示输入框与 ROI 调试框", "绿色为输入框，紫色为变化区域", options.debugBounds) { saveOptions(options.copy(debugBounds = it)) }
          OutlinedButton(onClick = { startActivity(Intent(this@MainActivity, FixtureActivity::class.java)) }, modifier = Modifier.fillMaxWidth()) { Text("输入框与局部变化演示") }
          OutlinedButton(onClick = { startActivity(Intent(this@MainActivity, EmbeddedActivity::class.java)) }, modifier = Modifier.fillMaxWidth()) { Text("Embedded Host 演示（无需无障碍）") }
          Text(runtime.status, style = MaterialTheme.typography.bodySmall, color = AgentPalette.Muted)
          TextButton(onClick = { showDebug = !showDebug }) { Text(if (showDebug) "收起调试信息" else "查看调试信息") }
          if (showDebug) {
            Text("最近观察的应用：${runtime.screen.packageName ?: "none"}")
            Text("窗口：${runtime.screen.windowId} · 修订：${runtime.screen.revision}")
            Text("Focused node：${runtime.screen.focusedInput?.nodeId ?: "none"}")
            Text("Input bounds：${runtime.screen.focusedInput?.bounds ?: "none"}")
            Text("Keyboard visible：${runtime.keyboardVisible} · Screen：${runtime.screenBounds}")
            Text("Last event：${runtime.lastEvent}")
            Text("Changed ratio：${"%.3f".format(runtime.changedRatio)} · ROI：${runtime.screen.changedRegions.size}")
            Text("VLM calls：${runtime.vlmCalls} · Agent：${runtime.state}")
          }
        }
        Text("AI 助手 · ${BuildConfig.VERSION_NAME}", modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 8.dp), style = MaterialTheme.typography.bodySmall, color = AgentPalette.Muted)
      }
    }
  }
}

@Composable private fun keyboardAwareField(): Modifier {
  val requester = remember { BringIntoViewRequester() }
  var focused by remember { mutableStateOf(false) }
  val imeBottom = WindowInsets.ime.getBottom(LocalDensity.current)
  LaunchedEffect(focused, imeBottom) { if (focused) { withFrameNanos { }; requester.bringIntoView() } }
  return Modifier.fillMaxWidth().bringIntoViewRequester(requester).onFocusChanged { focused = it.hasFocus }
}
@Composable fun AgentTheme(content: @Composable () -> Unit) = RuntimeTheme(content)

@Composable fun SettingsCard(title: String, content: @Composable ColumnScope.() -> Unit) {
  val shape = RoundedCornerShape(24.dp)
  Column(Modifier.fillMaxWidth().border(1.dp, AgentPalette.Line, shape).background(AgentPalette.Surface, shape).padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
    Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = AgentPalette.Text)
    content()
  }
}

@Composable private fun ExpandableSettingsCard(title: String, subtitle: String, glyph: AgentGlyph, expanded: Boolean, onToggle: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
  val shape = RoundedCornerShape(24.dp)
  Column(Modifier.fillMaxWidth().border(1.dp, AgentPalette.Line, shape).background(AgentPalette.Surface, shape).clip(shape)) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onToggle).semantics { contentDescription = "$title，${if (expanded) "收起" else "展开"}" }.padding(18.dp),
      verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
      Box(Modifier.size(38.dp).background(AgentPalette.Purple.copy(alpha = .08f), RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
        Glyph(glyph, Modifier.size(21.dp), AgentPalette.Purple)
      }
      Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = AgentPalette.Text)
        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = AgentPalette.Muted)
      }
      Text(if (expanded) "−" else "+", style = MaterialTheme.typography.titleLarge, color = AgentPalette.Muted)
    }
    if (expanded) Column(Modifier.padding(start = 18.dp, end = 18.dp, bottom = 18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { content() }
  }
}

@Composable private fun EntryChoice(title: String, glyph: AgentGlyph, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
  OutlinedButton(onClick, modifier.heightIn(min = 54.dp), shape = RoundedCornerShape(15.dp),
    border = androidx.compose.foundation.BorderStroke(1.dp, if (selected) AgentPalette.Purple.copy(alpha = .6f) else AgentPalette.Line),
    colors = ButtonDefaults.outlinedButtonColors(containerColor = if (selected) AgentPalette.Purple.copy(alpha = .08f) else Color.Transparent)) {
    Glyph(glyph, Modifier.size(19.dp), if (selected) AgentPalette.Purple else AgentPalette.Muted)
    Spacer(Modifier.width(8.dp))
    Text(title, color = if (selected) AgentPalette.Purple else AgentPalette.Muted, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
  }
}
@Composable fun SettingToggle(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
  Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
      Text(title, style = MaterialTheme.typography.bodyMedium, color = AgentPalette.Text)
      Text(subtitle, style = MaterialTheme.typography.bodySmall, color = AgentPalette.Muted)
    }
    Switch(checked, onChange, colors = SwitchDefaults.colors(checkedTrackColor = AgentPalette.Purple, checkedThumbColor = Color.White))
  }
}
