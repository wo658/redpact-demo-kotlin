package com.example.channel.storage

import io.lettuce.core.SetArgs
import io.lettuce.core.api.sync.RedisCommands
import tools.jackson.databind.ObjectMapper

data class Availability(val seats: Int, val waiting: Int)

class AvailabilityCache(private val redis: RedisCommands<String, String>) {
    private val json = ObjectMapper()

    fun read(daycareId: Long, load: () -> Availability): Availability {
        val key = "availability:v2:$daycareId"
        val cached = redis.get(key)
        if (cached != null) {
            val value = json.readTree(cached)
            return Availability(value.required("seats").asInt(), value.required("waiting").asInt())
        }
        val value = load()
        redis.set(key, json.writeValueAsString(value), SetArgs().ex(60))
        return value
    }
}
