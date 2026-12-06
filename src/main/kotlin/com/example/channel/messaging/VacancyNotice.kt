package com.example.channel.messaging

import org.apache.kafka.clients.consumer.ConsumerRecord
import org.apache.kafka.clients.producer.ProducerRecord

/** The daycare key and vacancy ID are the wire contract used by the original consumers. */
data class VacancyNotice(val daycare: String, val vacancy: String, val locale: String) {
    fun record(topic: String): ProducerRecord<String, String> =
        ProducerRecord(topic, daycare, vacancy).also {
            it.headers().add("notice-locale", locale.toByteArray(Charsets.UTF_8))
        }

    companion object {
        fun from(record: ConsumerRecord<String, String>): VacancyNotice {
            val locale = record.headers().lastHeader("notice-locale")?.value()?.toString(Charsets.UTF_8)
            return VacancyNotice(record.key(), record.value(), locale ?: "ko")
        }
    }
}
