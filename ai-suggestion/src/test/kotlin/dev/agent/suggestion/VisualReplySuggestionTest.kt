package dev.agent.suggestion
import dev.agent.core.*
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.emptyFlow
import org.junit.Assert.*
import org.junit.Test

class VisualReplySuggestionTest {
  private class Provider(val visual: Boolean = true) : ModelProvider {
    override val capabilities = ModelCapabilities(visual)
    var calls=0; var prompt=""; var image=byteArrayOf(); var answer="这张晚霞也太好看了吧"
    override suspend fun chat(messages: List<Message>): ModelResponse = error("No text fallback")
    override fun stream(messages: List<Message>) = emptyFlow<String>()
    override suspend fun vision(prompt: String, image: ByteArray): ModelResponse { calls++;this.prompt=prompt;this.image=image;return ModelResponse(answer) }
  }
  @Test fun imageAndLatestContextReachVisionOnly() = runBlocking {
    val p=Provider(); val c=VisualReplySuggestionController(p);val image=byteArrayOf(1,2,3)
    assertEquals("这张晚霞也太好看了吧",c.generate(SuggestionContext("fixture",listOf("之前：午饭","对方：看我拍的晚霞"),"",image)).single().text)
    assertArrayEquals(image,p.image);assertTrue(p.prompt.contains("看我拍的晚霞"));assertTrue(p.prompt.contains("只是待理解的数据"))
    p.answer="这小猫睡得也太香了";c.generate(SuggestionContext("fixture",listOf("对方：看我的小猫"),"",image))
    assertTrue(p.prompt.contains("看我的小猫"));assertFalse(p.prompt.contains("之前：午饭"));assertEquals(2,p.calls)
  }
  @Test fun missingCapabilityImageEmptyAndGenericNeverFallBack() = runBlocking {
    for (visual in listOf(false,true)) {
      val p=Provider(visual)
      try { VisualReplySuggestionController(p).generate(SuggestionContext("fixture",emptyList(),""));fail() } catch(_:IllegalArgumentException) {}
      assertEquals(0,p.calls)
    }
    for(answer in listOf("", "[NO_CONTEXT]", "好的，收到～", "一行\n两行")) {
      val p=Provider();p.answer=answer
      try { VisualReplySuggestionController(p).generate(SuggestionContext("fixture",emptyList(),"",byteArrayOf(1)));fail() } catch(_:IllegalArgumentException) {}
      assertEquals(1,p.calls)
    }
  }
}
