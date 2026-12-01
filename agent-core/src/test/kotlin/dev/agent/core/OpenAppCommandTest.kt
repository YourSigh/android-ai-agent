package dev.agent.core

import org.junit.Assert.*
import org.junit.Test

class OpenAppCommandTest {
  @Test fun explicitChineseAndEnglishCommands() {
    assertEquals("微信", OpenAppCommand.target("帮我打开微信App。"))
    assertEquals("微信", OpenAppCommand.target("能不能打开“微信”？"))
    assertEquals("Chrome", OpenAppCommand.target("please open Chrome"))
    assertEquals("WhatsApp", OpenAppCommand.target("open WhatsApp"))
    assertEquals("com.android.settings", OpenAppCommand.target("打开 com.android.settings"))
  }
  @Test fun informationalNegativeAndChainedRequestsDoNotExecute() {
    listOf("如何打开微信", "不要打开微信", "打开微信然后发消息", "open Chrome and send a message", "启动", "我想了解打开微信的方法").forEach {
      assertNull(it, OpenAppCommand.target(it))
    }
  }
}
