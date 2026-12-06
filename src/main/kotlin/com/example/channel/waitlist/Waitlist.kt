package com.example.channel.waitlist

/**
 * The waitlist of one daycare. Users wait in join order, and a vacancy
 * notifies the users at the front. This in-memory version holds the rules;
 * a MySQL-backed one replaces the storage later.
 */
class Waitlist {
    private val users = ArrayList<Long>()

    /** Adds the user if absent and returns their 1-based position. */
    fun join(userId: Long): Int {
        val at = users.indexOf(userId)
        if (at >= 0) {
            return at + 1
        }
        users.add(userId)
        return users.size
    }

    /** Removes and returns up to [seats] users from the front, in order. */
    fun openSeats(seats: Int): List<Long> {
        require(seats > 0) { "seats must be positive, got $seats" }
        val front = users.take(seats)
        users.subList(0, front.size).clear()
        return front
    }

    fun waiting(): List<Long> = users.toList()
}
