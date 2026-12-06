package com.example.channel.storage

import io.lettuce.core.RedisClient
import io.lettuce.core.RedisURI
import io.lettuce.core.SetArgs
import org.junit.jupiter.api.Tag
import java.sql.DriverManager
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class StorageSmokeTest {
    @Test
    @Tag("mysql")
    fun `application user can write and read a waitlist position`() {
        val host = requiredEnv("MYSQL_HOST")
        val port = requiredEnv("MYSQL_PORT")
        val database = requiredEnv("CHANNEL_DB_NAME")
        val url = "jdbc:mysql://$host:$port/$database?connectTimeout=5000&socketTimeout=5000"
        val user = requiredEnv("CHANNEL_DB_USER")
        val password = requiredEnv("CHANNEL_DB_PASSWORD")
        DriverManager.getConnection(url, user, password).use { connection ->
            connection.createStatement().use { sql ->
                sql.execute("CREATE TEMPORARY TABLE waitlist_probe (position_no INT PRIMARY KEY)")
                assertEquals(1, sql.executeUpdate("INSERT INTO waitlist_probe VALUES (17)"))
                sql.executeQuery("SELECT position_no FROM waitlist_probe").use { rows ->
                    assertTrue(rows.next())
                    assertEquals(17, rows.getInt(1))
                }
            }
        }
    }

    @Test
    @Tag("redis")
    fun `old and new readers can cache availability during a rollout`() {
        val uri = RedisURI.create(requiredEnv("REDIS_HOST"), requiredEnv("REDIS_PORT").toInt())
        val client = RedisClient.create(uri)
        try {
            client.connect().use { connection ->
                val cache = connection.sync()
                val daycareId = UUID.randomUUID().leastSignificantBits
                val key = "availability:v1:$daycareId"
                assertEquals("OK", cache.set(key, "3", SetArgs().ex(60)))
                assertEquals("3", cache.get(key))
                assertTrue(cache.ttl(key) in 0..60)
                val availability = AvailabilityCache(cache)
                val current = Availability(seats = 2, waiting = 17)
                assertEquals(current, availability.read(daycareId) { current })
                assertEquals(current, availability.read(daycareId) { error("Unexpected cache miss") })
                assertEquals("3", cache.get(key))
                assertTrue(cache.ttl("availability:v2:$daycareId") in 0..60)
                assertEquals(2L, cache.del(key, "availability:v2:$daycareId"))
            }
        } finally {
            client.shutdown()
        }
    }

    private fun requiredEnv(name: String): String =
        assertNotNull(System.getenv(name), "Redpact must supply $name")
}
