package com.example.channel.llm

import com.example.channel.ChannelApplication
import org.junit.jupiter.api.Tag
import org.springframework.boot.WebApplicationType
import org.springframework.boot.builder.SpringApplicationBuilder
import org.springframework.web.client.RestClient
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@Tag("cloud")
class CloudSmokeTest {
    @Test
    fun `application sends a chat completion using injected cloud settings`() {
        SpringApplicationBuilder(ChannelApplication::class.java)
            .web(WebApplicationType.NONE)
            .run().use { context ->
                assertTrue(context.containsBean("llmClient"), "Expected the configured LLM client")
                val client = context.getBean("llmClient", RestClient::class.java)
                val response = client.post().uri("/chat/completions")
                    .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                    .body(mapOf("model" to "gpt-4o", "messages" to listOf(
                        mapOf("role" to "user", "content" to "redpact-smoke")
                    )))
                    .retrieve().body(tools.jackson.databind.JsonNode::class.java)
                assertEquals("Echo: redpact-smoke", response?.at("/choices/0/message/content")?.asString())
            }
    }
}
