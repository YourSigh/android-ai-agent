package dev.agent.demo

import android.app.Activity
import android.os.Bundle
import android.graphics.Color
import android.view.View
import android.widget.*
import dev.agent.runtime.AgentAccessibilityService

/** Real Android editable nodes exercise global observation and keyboard movement. */
class FixtureActivity : Activity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    val column = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(28, 70, 28, 24) }
    val scroll = ScrollView(this).apply { isFillViewport = true; fitsSystemWindows = true; addView(column) }; setContentView(scroll)
    column.addView(TextView(this).apply { text = "输入与局部变化演示"; textSize = 24f })
    column.addView(TextView(this).apply { text = "启动助手后点击输入框并弹出键盘。点击键盘左上方的星星生成回复，再点填入图标替换草稿。发送由你操作。" })
    val content = TextView(this).apply { text = "朋友：今晚一起吃饭吗？"; textSize = 20f; setPadding(0, 60, 0, 60) }
    column.addView(content)
    var changes = 0
    column.addView(Button(this).apply { text = "改变局部区域"; setOnClickListener {
      changes++; content.text = "朋友：今晚 ${18 + changes % 4} 点一起吃饭吗？（$changes）"
      content.setBackgroundColor(if (changes % 2 == 0) Color.WHITE else Color.rgb(218, 240, 220))
    } })
    column.addView(Button(this).apply { text = "手动刷新截图"; setOnClickListener { AgentAccessibilityService.connected?.capture(true) } })
    column.addView(Button(this).apply { text = "理解当前 ROI（会上传局部图片）"; setOnClickListener { AgentAccessibilityService.connected?.understandRegion() } })
    column.addView(Button(this).apply { text = "验证点击：改变局部区域"; setOnClickListener {
      val state = AgentAccessibilityService.snapshot.value.screen
      state.visibleNodes.firstOrNull { it.text == "改变局部区域" }?.let { AgentAccessibilityService.connected?.click(it.id) }
    } })
    column.addView(View(this), LinearLayout.LayoutParams(1, 360))
    column.addView(EditText(this).apply { id = View.generateViewId(); hint = "输入消息"; minLines = 2; setSingleLine(false)
      setOnFocusChangeListener { _, focused ->
        if (focused) scroll.postDelayed({ scroll.smoothScrollTo(0, column.height) }, 400)
      } })
    if (BuildConfig.DEBUG) column.addView(Button(this).apply { text = "显示本地测试建议（先聚焦输入框）"; setOnClickListener { AgentAccessibilityService.connected?.showTestSuggestion() } })
    column.addView(Button(this).apply { text = "发送（仅本地演示）"; setOnClickListener { Toast.makeText(this@FixtureActivity, "由用户点击发送", Toast.LENGTH_SHORT).show() } })
    column.addView(Button(this).apply { text = "返回（验证 Action）"; setOnClickListener { AgentAccessibilityService.connected?.back() } })
  }
  override fun onResume() { super.onResume(); AgentAccessibilityService.fixtureMode = true }
  override fun onPause() { AgentAccessibilityService.fixtureMode = false; super.onPause() }
}
