package com.example.channel.storage

import com.example.channel.ChannelApplication
import org.flywaydb.core.Flyway
import org.springframework.boot.WebApplicationType
import org.springframework.boot.builder.SpringApplicationBuilder
import org.junit.jupiter.api.Tag
import java.sql.DriverManager
import java.sql.SQLIntegrityConstraintViolationException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

@Tag("mysql")
class WaitlistMigrationTest {
    @Test
    fun `an upgrade keeps the first signup and rejects future duplicates`() {
        val env = System.getenv()
        val url = "jdbc:mysql://${env.getValue("MYSQL_HOST")}:${env.getValue("MYSQL_PORT")}/${env.getValue("CHANNEL_DB_NAME")}"
        val user = env.getValue("CHANNEL_DB_USER")
        val password = env.getValue("CHANNEL_DB_PASSWORD")
        val config = Flyway.configure().dataSource(url, user, password)
        DriverManager.getConnection(url, user, password).use { connection ->
            connection.createStatement().use { sql ->
                val existingTables = """
                    SELECT COUNT(*) FROM information_schema.tables
                    WHERE table_schema = DATABASE()
                      AND table_name IN ('waitlist_entry', 'flyway_schema_history')
                """.trimIndent()
                sql.executeQuery(existingTables).use { rows ->
                    assertTrue(rows.next())
                    assertEquals(0, rows.getInt(1), "The migration fixture requires its own empty tables")
                }
                try {
                    assertEquals(1, config.target("1").load().migrate().migrationsExecuted)
                    sql.executeUpdate("INSERT INTO waitlist_entry (daycare_id, user_id) VALUES (7, 9), (7, 3), (7, 9), (8, 9)")
                    SpringApplicationBuilder(ChannelApplication::class.java).web(WebApplicationType.NONE).run().use { app ->
                        val latest = app.getBean(Flyway::class.java)
                        assertEquals("2", latest.info().current().version.version)
                        assertEquals(0, latest.migrate().migrationsExecuted)
                    }
                    sql.executeQuery("SELECT daycare_id, user_id FROM waitlist_entry ORDER BY entry_id").use { rows ->
                        val waiting = buildList {
                            while (rows.next()) {
                                add(rows.getLong(1) to rows.getLong(2))
                            }
                        }
                        assertEquals(listOf(7L to 9L, 7L to 3L, 8L to 9L), waiting)
                    }
                    assertFailsWith<SQLIntegrityConstraintViolationException> {
                        sql.executeUpdate("INSERT INTO waitlist_entry (daycare_id, user_id) VALUES (7, 9)")
                    }
                } finally {
                    sql.executeUpdate("DROP TABLE IF EXISTS waitlist_entry, flyway_schema_history")
                }
            }
        }
    }
}
