package com.example.channel.llm

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.core.env.Environment
import org.springframework.web.client.RestClient

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = ["LLM_BASE_URL"])
class LlmConfiguration {
    @Bean
    fun llmClient(environment: Environment): RestClient {
        val url = environment.getRequiredProperty("LLM_BASE_URL")
        val key = environment.getRequiredProperty("LLM_API_KEY")
        require(key.isNotBlank()) { "LLM_API_KEY must be set" }
        return RestClient.builder()
            .baseUrl(url)
            .defaultHeaders { it.setBearerAuth(key) }
            .build()
    }
}
