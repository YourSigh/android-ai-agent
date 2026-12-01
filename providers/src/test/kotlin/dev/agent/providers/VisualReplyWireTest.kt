package dev.agent.providers

import dev.agent.suggestion.*
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.*
import okhttp3.tls.*
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.TimeUnit

class VisualReplyWireTest {
  @Test fun clickContextProducesMultimodalVisionRequestAndNaturalResponse() {
    val certificate=HeldCertificate.Builder().addSubjectAlternativeName("localhost").build()
    val serverTls=HandshakeCertificates.Builder().heldCertificate(certificate).build()
    val clientTls=HandshakeCertificates.Builder().addTrustedCertificate(certificate.certificate).build()
    MockWebServer().use { server ->
      server.useHttps(serverTls.sslSocketFactory(),false);server.start()
      val p=OpenAICompatibleProvider(ProviderConfig(server.url("/v1").toString(),"synthetic-test-key","text-fixture","vision-fixture",true))
      p.client=OkHttpClient.Builder().sslSocketFactory(clientTls.sslSocketFactory(),clientTls.trustManager).build()
      server.enqueue(MockResponse().setBody("""{"choices":[{"message":{"content":"这晚霞也太好看了吧"}}]}"""))
      val image=byteArrayOf(0xff.toByte(),0xd8.toByte(),0xff.toByte(),0xd9.toByte())
      runBlocking { assertEquals("这晚霞也太好看了吧",VisualReplySuggestionController(p).generate(SuggestionContext("synthetic.chat",listOf("对方：今天的晚霞"),"",image)).single().text) }
      val req=server.takeRequest(2,TimeUnit.SECONDS)!!;val body=JSONObject(req.body.readUtf8())
      assertEquals("/v1/chat/completions",req.path);assertEquals("vision-fixture",body.getString("model"));assertFalse(body.getBoolean("stream"))
      val content=body.getJSONArray("messages").getJSONObject(0).getJSONArray("content")
      assertEquals("text",content.getJSONObject(0).getString("type"));assertTrue(content.getJSONObject(0).getString("text").contains("今天的晚霞"))
      assertEquals("image_url",content.getJSONObject(1).getString("type"));assertEquals("data:image/jpeg;base64,/9j/2Q==",content.getJSONObject(1).getJSONObject("image_url").getString("url"))
      assertEquals(1,server.requestCount)
    }
  }
}
