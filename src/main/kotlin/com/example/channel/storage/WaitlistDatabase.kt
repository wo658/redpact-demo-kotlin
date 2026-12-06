package com.example.channel.storage

import org.flywaydb.core.Flyway
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.core.env.Environment

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = ["MYSQL_HOST"])
class WaitlistDatabase {
    @Bean(initMethod = "migrate")
    fun waitlistMigrations(env: Environment): Flyway {
        val host = env.getRequiredProperty("MYSQL_HOST")
        val port = env.getRequiredProperty("MYSQL_PORT")
        val database = env.getRequiredProperty("CHANNEL_DB_NAME")
        return Flyway.configure().dataSource(
            "jdbc:mysql://$host:$port/$database",
            env.getRequiredProperty("CHANNEL_DB_USER"),
            env.getRequiredProperty("CHANNEL_DB_PASSWORD"),
        ).load()
    }
}
