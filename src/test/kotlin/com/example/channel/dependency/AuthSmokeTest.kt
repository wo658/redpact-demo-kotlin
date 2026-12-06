package com.example.channel.dependency

import org.junit.jupiter.api.Tag
import org.springframework.http.MediaType
import org.springframework.web.client.RestClient
import tools.jackson.databind.JsonNode
import tools.jackson.databind.json.JsonMapper
import java.util.Base64
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

@Tag("auth")
class AuthSmokeTest {
    @Test
    fun `issuer publishes the key used by its access tokens`() {
        val issuer = assertNotNull(System.getenv("AUTH_ISSUER"), "Expected the auth service issuer")
        val clientId = assertNotNull(System.getenv("AUTH_SMOKE_CLIENT_ID"))
        val clientSecret = assertNotNull(System.getenv("AUTH_SMOKE_CLIENT_SECRET"))
        val client = RestClient.create()
        val discovery = assertNotNull(client.get().uri("$issuer/.well-known/openid-configuration")
            .retrieve().body(JsonNode::class.java))
        assertEquals(issuer, discovery.required("issuer").asString())

        val token = assertNotNull(client.post().uri(discovery.required("token_endpoint").asString())
            .headers { it.setBasicAuth(clientId, clientSecret) }
            .contentType(MediaType.APPLICATION_FORM_URLENCODED)
            .body("grant_type=client_credentials")
            .retrieve().body(JsonNode::class.java))
        assertEquals("bearer", token.required("token_type").asString().lowercase())

        val parts = token.required("access_token").asString().split('.')
        assertEquals(3, parts.size)
        val (header, claims, signature) = parts
        assertTrue(signature.isNotBlank(), "Expected a signed access token")
        assertEquals(issuer, decodePart(claims).required("iss").asString())

        val jwks = assertNotNull(client.get().uri(discovery.required("jwks_uri").asString())
            .retrieve().body(JsonNode::class.java))
        val keyIds = jwks.required("keys").values().map { it.required("kid").asString() }
        assertContains(keyIds, decodePart(header).required("kid").asString())
    }

    private fun decodePart(part: String): JsonNode =
        JsonMapper.shared().readTree(Base64.getUrlDecoder().decode(part))
}
