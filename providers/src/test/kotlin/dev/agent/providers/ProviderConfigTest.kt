package dev.agent.providers

import org.junit.Assert.*
import org.junit.Test

class ProviderConfigTest {
  @Test fun acceptsBaseAndCompleteEndpoint() {
    assertEquals("https://example.com/v1/chat/completions", ProviderConfig("https://example.com/v1/", "k", "m").endpoint())
    assertEquals("https://example.com/v1/chat/completions", ProviderConfig("https://example.com/v1/chat/completions", "k", "m").endpoint())
  }
  @Test(expected = IllegalArgumentException::class) fun refusesCleartextKeyTransport() {
    ProviderConfig("http://example.com", "key", "model").endpoint()
  }
}
