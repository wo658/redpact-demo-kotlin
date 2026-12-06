package com.example.channel.dependency

import org.junit.jupiter.api.Tag
import org.springframework.http.MediaType
import org.springframework.web.client.RestClient
import tools.jackson.databind.JsonNode
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

@Tag("opensearch")
class OpenSearchSmokeTest {
    @Test
    fun `a daycare can be found by name after indexing`() {
        val endpoint = assertNotNull(System.getenv("OPENSEARCH_URL"), "Expected the OpenSearch service URL")
        val client = RestClient.create(endpoint)
        val index = "/daycare-smoke-${UUID.randomUUID()}"
        client.put().uri(index).contentType(MediaType.APPLICATION_JSON)
            .body("""{"mappings":{"properties":{"name":{"type":"keyword"}}}}""")
            .retrieve().toBodilessEntity()
        try {
            client.put().uri("$index/_doc/1?refresh=true").contentType(MediaType.APPLICATION_JSON)
                .body("""{"name":"Oak Daycare"}""")
                .retrieve().toBodilessEntity()
            val result = assertNotNull(client.post().uri("$index/_search").contentType(MediaType.APPLICATION_JSON)
                .body("""{"query":{"term":{"name":"Oak Daycare"}}}""")
                .retrieve().body(JsonNode::class.java))
            val documentIds = result.required("hits").required("hits").values().map { it.required("_id").asString() }
            assertEquals(listOf("1"), documentIds)
        } finally {
            client.delete().uri(index).retrieve().toBodilessEntity()
        }
    }
}
