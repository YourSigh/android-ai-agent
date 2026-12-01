package dev.agent.providers

import dev.agent.core.Message
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.toList
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.*
import okhttp3.tls.*
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.TimeUnit

class ProviderIntegrationTest {
  private fun fixture(test: (MockWebServer, OpenAICompatibleProvider) -> Unit) {
    val certificate = HeldCertificate.Builder().addSubjectAlternativeName("localhost").build()
    val serverTls = HandshakeCertificates.Builder().heldCertificate(certificate).build()
    val clientTls = HandshakeCertificates.Builder().addTrustedCertificate(certificate.certificate).build()
    MockWebServer().use { server ->
      server.useHttps(serverTls.sslSocketFactory(), false); server.start()
      val provider = OpenAICompatibleProvider(ProviderConfig(server.url("/v1").toString(), "test-key", "test-model", "test-vision", true))
      provider.client = OkHttpClient.Builder().sslSocketFactory(clientTls.sslSocketFactory(), clientTls.trustManager).build()
      test(server, provider)
    }
  }
  @Test fun chatUsesConfiguredEndpointAndParsesResponse() = fixture { server, provider ->
    server.enqueue(MockResponse().setBody("""{"choices":[{"message":{"content":"hello"}}]}"""))
    runBlocking { assertEquals("hello", provider.chat(listOf(Message("user", "question"))).text) }
    val request = server.takeRequest(2, TimeUnit.SECONDS)!!
    assertEquals("/v1/chat/completions", request.path)
    assertEquals("Bearer test-key", request.getHeader("Authorization"))
  }
  @Test fun streamCombinesEventsUntilDone() = fixture { server, provider ->
    server.enqueue(MockResponse().setHeader("Content-Type", "text/event-stream").setBody(
      "data: {\"choices\":[{\"delta\":{\"content\":\"hi\"}}]}\n\n" +
      "data: {\"choices\":[{\"delta\":{\"content\":\"!\"}}]}\n\n" + "data: [DONE]\n\n"))
    runBlocking { assertEquals(listOf("hi", "!"), provider.stream(listOf(Message("user", "question"))).toList()) }
  }
  @Test fun explicitlyAttachedPageUsesOnlyConfiguredVisionModel() = fixture { server, provider ->
    server.enqueue(MockResponse().setBody("""{"choices":[{"message":{"content":"fixture page summary"}}]}"""))
    runBlocking {
      assertEquals("fixture page summary", provider.vision("summarize the current fixture page", byteArrayOf(1, 2, 3)).text)
    }
    val request = server.takeRequest(2, TimeUnit.SECONDS)!!
    val body = JSONObject(request.body.readUtf8())
    assertEquals("test-vision", body.getString("model"))
    val content = body.getJSONArray("messages").getJSONObject(0).getJSONArray("content")
    assertEquals("summarize the current fixture page", content.getJSONObject(0).getString("text"))
    assertEquals("data:image/jpeg;base64,AQID", content.getJSONObject(1).getJSONObject("image_url").getString("url"))
  }
  @Test fun cancellationInterruptsStalledRequest() = fixture { server, provider ->
    server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE))
    runBlocking {
      try { withTimeout(250) { provider.chat(listOf(Message("user", "question"))) }; fail("request must cancel") }
      catch (_: TimeoutCancellationException) { }
    }
  }
}
