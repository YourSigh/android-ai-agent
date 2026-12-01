package dev.agent.runtime
import dev.agent.perception.Bounds
import org.junit.Assert.*
import org.junit.Test
class InputReplyCaptureBoundsTest {
  @Test fun cropExcludesComposerKeyboardAndStatus() {
    assertEquals(Bounds(0,24,1080,1200),InputReplyCaptureBounds.conversation(Bounds(0,0,1080,1920),Bounds(20,1200,1000,1300),24,listOf(Bounds(0,1300,1080,1920)),emptyList()))
  }
  @Test fun overlappingWindowWrongAnchorAndRotationFailClosed() {
    val app=Bounds(0,0,1080,1920);val input=Bounds(20,1200,1000,1300)
    assertNull(InputReplyCaptureBounds.conversation(app,input,24,emptyList(),listOf(Bounds(100,200,600,800))))
    assertNull(InputReplyCaptureBounds.conversation(Bounds(0,0,1920,1080),input,24,emptyList(),emptyList()))
    assertNull(InputReplyCaptureBounds.conversation(app,Bounds(0,20,1000,100),24,emptyList(),emptyList()))
  }
  @Test fun stopRevokesOnlyReplyGrants() {
    assertEquals(setOf("existing-chat-grant"),InputReplyConsentKey.withoutReplyGrants(setOf("reply:one","reply:two","existing-chat-grant")))
  }
  @Test fun permissionIsPurposeAndDestinationScoped() {
    val a=InputReplyConsentKey.of("app.one","https://provider.example/v1/chat/completions","vision")
    assertTrue(a.startsWith("reply:"))
    assertNotEquals(a,InputReplyConsentKey.of("app.two","https://provider.example/v1/chat/completions","vision"))
    assertNotEquals(a,InputReplyConsentKey.of("app.one","https://other.example/v1/chat/completions","vision"))
    assertNotEquals(a,InputReplyConsentKey.of("app.one","https://provider.example/v1/chat/completions","new-vision"))
  }
}
