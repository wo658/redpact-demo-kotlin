package com.example.channel.messaging

import org.apache.kafka.clients.admin.Admin
import org.apache.kafka.clients.admin.NewTopic
import org.apache.kafka.clients.consumer.KafkaConsumer
import org.apache.kafka.clients.producer.KafkaProducer
import org.apache.kafka.clients.producer.ProducerRecord
import org.apache.kafka.common.TopicPartition
import org.apache.kafka.common.serialization.StringDeserializer
import org.apache.kafka.common.serialization.StringSerializer
import java.io.File
import java.util.Properties
import java.time.Duration
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

class KafkaDeliveryTest {
    @Test
    fun `new consumers replay legacy vacancies and old consumers can read new records`() {
        val bootstrap = assertNotNull(System.getenv("KAFKA_BOOTSTRAP_SERVERS"), "Kafka endpoint is missing")
        val config = mapOf("bootstrap.servers" to bootstrap, "default.api.timeout.ms" to "30000")
        val topic = "vacancy-" + UUID.randomUUID()
        val settings = Properties().apply {
            File("infra/kafka/vacancy-topic.properties").inputStream().use { load(it) }
        }
        Admin.create(config).use { admin ->
            val definition = NewTopic(topic, 2, 1.toShort()).configs(settings.stringPropertyNames().associateWith(settings::getProperty))
            admin.createTopics(listOf(definition)).all().get(30, TimeUnit.SECONDS)
            try {
                verifyReplay(config, topic)
            } finally {
                admin.deleteTopics(listOf(topic)).all().get(30, TimeUnit.SECONDS)
            }
        }
    }

    private fun verifyReplay(config: Map<String, String>, topic: String) {
        val legacy = VacancyNotice("daycare-7", "vacancy-42", "ko")
        val current = VacancyNotice("daycare-7", "vacancy-43", "en")
        val first = KafkaProducer(config, StringSerializer(), StringSerializer()).use { producer ->
            val first = producer.send(ProducerRecord(topic, legacy.daycare, legacy.vacancy)).get(30, TimeUnit.SECONDS)
            val second = producer.send(current.record(topic)).get(30, TimeUnit.SECONDS)
            assertEquals(first.partition(), second.partition())
            first
        }
        val partition = TopicPartition(topic, first.partition())
        KafkaConsumer(config, StringDeserializer(), StringDeserializer()).use { consumer ->
            consumer.assign(listOf(partition))
            consumer.seek(partition, first.offset())
            val replay = mutableListOf<VacancyNotice>()
            val ids = mutableListOf<String>()
            val deadline = System.nanoTime() + Duration.ofSeconds(30).toNanos()
            while (replay.size < 2 && System.nanoTime() < deadline) {
                for (record in consumer.poll(Duration.ofMillis(500)).records(partition)) {
                    ids.add(record.value())
                    replay.add(VacancyNotice.from(record))
                }
            }
            assertEquals(listOf(legacy.vacancy, current.vacancy), ids)
            assertEquals(listOf(legacy, current), replay)
        }
    }
}
