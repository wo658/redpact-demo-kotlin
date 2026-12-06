package com.example.channel.integration

import com.example.channel.llm.LlmConfiguration
import com.example.channel.messaging.VacancyNotice
import com.example.channel.storage.Availability
import com.example.channel.storage.AvailabilityCache
import io.lettuce.core.RedisClient
import io.lettuce.core.RedisURI
import org.apache.kafka.clients.admin.Admin
import org.apache.kafka.clients.admin.NewTopic
import org.apache.kafka.clients.consumer.KafkaConsumer
import org.apache.kafka.clients.producer.KafkaProducer
import org.apache.kafka.common.TopicPartition
import org.apache.kafka.common.serialization.StringDeserializer
import org.apache.kafka.common.serialization.StringSerializer
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Timeout
import org.springframework.core.env.StandardEnvironment
import org.springframework.http.MediaType
import org.springframework.http.client.SimpleClientHttpRequestFactory
import org.springframework.web.client.RestClient
import tools.jackson.databind.JsonNode
import tools.jackson.databind.json.JsonMapper
import java.net.URI
import java.sql.DriverManager
import java.sql.SQLException
import java.time.Duration
import java.util.Base64
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

@Tag("all-infra")
class WaitlistInfrastructureTest {
    @Test
    @Timeout(90)
    fun `an authenticated waitlist signup flows through the infrastructure`() {
        val fixture = UUID.randomUUID()
        val daycareId = fixture.mostSignificantBits and Long.MAX_VALUE
        val (storedFixture, availability) = storeSignup(fixture, daycareId, authSubject())
        verifyAvailabilityCache(daycareId, availability)
        val notice = VacancyNotice(daycareId.toString(), storedFixture.toString(), "en")
        val delivered = deliverNotice(notice, "waitlist-$fixture")
        val indexedFixture = indexAndFindNotice(delivered)
        assertEquals(fixture, indexedFixture)
        assertCompletionEcho(indexedFixture)
    }

    private fun authSubject(): String {
        val issuer = URI.create(requiredEnv("AUTH_ISSUER"))
        val client = httpClient(issuer.toString())
        val discovery = assertNotNull(client.get().uri("$issuer/.well-known/openid-configuration")
            .retrieve().body(JsonNode::class.java))
        assertEquals(issuer.toString(), discovery.required("issuer").asString())
        val tokenEndpoint = URI.create(discovery.required("token_endpoint").asString())
        assertEquals(issuer.scheme, tokenEndpoint.scheme)
        assertEquals(issuer.authority, tokenEndpoint.authority)

        val token = assertNotNull(client.post().uri(tokenEndpoint)
            .headers { it.setBasicAuth(requiredEnv("AUTH_SMOKE_CLIENT_ID"), requiredEnv("AUTH_SMOKE_CLIENT_SECRET")) }
            .contentType(MediaType.APPLICATION_FORM_URLENCODED)
            .body("grant_type=client_credentials")
            .retrieve().body(JsonNode::class.java))
        assertEquals("bearer", token.required("token_type").asString().lowercase())
        val parts = token.required("access_token").asString().split('.')
        assertEquals(3, parts.size)
        assertTrue(parts[2].isNotBlank(), "Expected a signed access token")
        val claims = JsonMapper.shared().readTree(Base64.getUrlDecoder().decode(parts[1]))
        assertEquals(issuer.toString(), claims.required("iss").asString())
        return claims.required("sub").asString().also {
            assertTrue(it.isNotBlank(), "Expected an auth subject")
        }
    }

    private fun storeSignup(fixture: UUID, daycareId: Long, subject: String): Pair<UUID, Availability> {
        val host = requiredEnv("MYSQL_HOST")
        val port = requiredEnv("MYSQL_PORT")
        val database = requiredEnv("CHANNEL_DB_NAME")
        val jdbc = "jdbc:mysql://$host:$port/$database?connectTimeout=5000&socketTimeout=5000"
        return DriverManager.getConnection(jdbc, requiredEnv("CHANNEL_DB_USER"), requiredEnv("CHANNEL_DB_PASSWORD"))
            .use { db ->
                db.createStatement().use { sql ->
                    sql.execute(
                        """
                        CREATE TEMPORARY TABLE integration_signup (
                            fixture_id CHAR(36) PRIMARY KEY,
                            daycare_id BIGINT NOT NULL,
                            auth_subject VARCHAR(255) NOT NULL
                        )
                        """.trimIndent(),
                    )
                }
                db.prepareStatement("INSERT INTO integration_signup VALUES (?, ?, ?)").use { insert ->
                    insert.setString(1, fixture.toString())
                    insert.setLong(2, daycareId)
                    insert.setString(3, subject)
                    assertEquals(1, insert.executeUpdate())
                    val duplicate = assertFailsWith<SQLException> { insert.executeUpdate() }
                    assertEquals(1062, duplicate.errorCode)
                }
                db.prepareStatement(
                    "SELECT fixture_id, auth_subject, COUNT(*) AS waiting FROM integration_signup " +
                        "WHERE daycare_id = ? GROUP BY fixture_id, auth_subject",
                ).use { select ->
                    select.setLong(1, daycareId)
                    select.executeQuery().use { rows ->
                        assertTrue(rows.next(), "Expected the authenticated signup")
                        val storedFixture = UUID.fromString(rows.getString("fixture_id"))
                        assertTrue(rows.getString("auth_subject") == subject, "Signup should belong to the authenticated subject")
                        val availability = Availability(seats = 2, waiting = rows.getInt("waiting"))
                        assertTrue(!rows.next(), "Expected a single stored signup")
                        assertEquals(Availability(seats = 2, waiting = 1), availability)
                        storedFixture to availability
                    }
                }
            }
    }

    private fun verifyAvailabilityCache(daycareId: Long, availability: Availability) {
        val redisUri = RedisURI.Builder.redis(requiredEnv("REDIS_HOST"), requiredEnv("REDIS_PORT").toInt())
            .withTimeout(Duration.ofSeconds(5)).build()
        val redis = RedisClient.create(redisUri)
        try {
            redis.connect().use { connection ->
                val commands = connection.sync()
                val cache = AvailabilityCache(commands)
                try {
                    assertEquals(availability, cache.read(daycareId) { availability })
                    assertEquals(availability, cache.read(daycareId) { error("Expected the database result in Redis") })
                } finally {
                    commands.del("availability:v2:$daycareId")
                }
            }
        } finally {
            redis.shutdown()
        }
    }

    private fun deliverNotice(notice: VacancyNotice, topic: String): VacancyNotice {
        val config = mapOf(
            "bootstrap.servers" to requiredEnv("KAFKA_BOOTSTRAP_SERVERS"),
            "default.api.timeout.ms" to "10000",
            "request.timeout.ms" to "5000",
        )
        return Admin.create(config).use { admin ->
            admin.createTopics(listOf(NewTopic(topic, 1, 1.toShort()))).all().get(10, TimeUnit.SECONDS)
            try {
                val metadata = KafkaProducer(config, StringSerializer(), StringSerializer()).use { producer ->
                    producer.send(notice.record(topic)).get(10, TimeUnit.SECONDS)
                }
                val partition = TopicPartition(topic, metadata.partition())
                KafkaConsumer(config, StringDeserializer(), StringDeserializer()).use { consumer ->
                    consumer.assign(listOf(partition))
                    consumer.seek(partition, metadata.offset())
                    val delivered = pollNotice(consumer, partition, metadata.offset())
                    assertEquals(notice, delivered)
                    delivered
                }
            } finally {
                admin.deleteTopics(listOf(topic)).all().get(10, TimeUnit.SECONDS)
            }
        }
    }

    private fun pollNotice(
        consumer: KafkaConsumer<String, String>,
        partition: TopicPartition,
        offset: Long,
    ): VacancyNotice {
        val deadline = System.nanoTime() + Duration.ofSeconds(10).toNanos()
        while (System.nanoTime() < deadline) {
            val record = consumer.poll(Duration.ofMillis(250)).records(partition).firstOrNull()
            if (record != null) {
                assertEquals(offset, record.offset())
                return VacancyNotice.from(record)
            }
        }
        error("Kafka did not deliver the published vacancy within ten seconds")
    }

    private fun indexAndFindNotice(delivered: VacancyNotice): UUID {
        val client = httpClient(requiredEnv("OPENSEARCH_URL"))
        val index = "/waitlist-${delivered.vacancy}"
        client.put().uri(index).contentType(MediaType.APPLICATION_JSON)
            .body("""{"mappings":{"properties":{"vacancy":{"type":"keyword"}}}}""")
            .retrieve().toBodilessEntity()
        try {
            client.put().uri("$index/_doc/${delivered.vacancy}?refresh=true").contentType(MediaType.APPLICATION_JSON)
                .body(mapOf("daycare" to delivered.daycare, "vacancy" to delivered.vacancy, "locale" to delivered.locale))
                .retrieve().toBodilessEntity()
            val result = assertNotNull(client.post().uri("$index/_search").contentType(MediaType.APPLICATION_JSON)
                .body(mapOf("query" to mapOf("term" to mapOf("vacancy" to delivered.vacancy))))
                .retrieve().body(JsonNode::class.java))
            val hit = result.required("hits").required("hits").values().single()
            assertEquals(delivered.vacancy, hit.required("_id").asString())
            val source = hit.required("_source")
            assertEquals(delivered.daycare, source.required("daycare").asString())
            assertEquals(delivered.locale, source.required("locale").asString())
            return UUID.fromString(source.required("vacancy").asString())
        } finally {
            client.delete().uri(index).retrieve().toBodilessEntity()
        }
    }

    private fun assertCompletionEcho(fixture: UUID) {
        val prompt = "waitlist-fixture:$fixture"
        val client = LlmConfiguration().llmClient(StandardEnvironment())
        val response = assertNotNull(client.post().uri("/chat/completions").contentType(MediaType.APPLICATION_JSON)
            .body(mapOf("model" to "gpt-4o", "messages" to listOf(mapOf("role" to "user", "content" to prompt))))
            .retrieve().body(JsonNode::class.java))
        assertEquals("Echo: $prompt", response.at("/choices/0/message/content").asString())
    }

    private fun httpClient(url: String): RestClient {
        val requestFactory = SimpleClientHttpRequestFactory().apply {
            setConnectTimeout(5000)
            setReadTimeout(5000)
        }
        return RestClient.builder().baseUrl(url).requestFactory(requestFactory).build()
    }

    private fun requiredEnv(name: String): String =
        assertNotNull(System.getenv(name)?.takeIf { it.isNotBlank() }, "Redpact must supply $name")
}
