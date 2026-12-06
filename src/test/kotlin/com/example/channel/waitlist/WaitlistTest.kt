package com.example.channel.waitlist

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class WaitlistTest {
    private data class VacancyCase(
        val name: String,
        val joined: List<Long>,
        val seats: Int,
        val notified: List<Long>,
        val remaining: List<Long>,
    )

    @Test
    fun `vacancy notifies users in join order`() {
        val cases = listOf(
            VacancyCase("one seat takes the first", listOf(7, 3, 9), 1, listOf(7), listOf(3, 9)),
            VacancyCase("two seats take the first two", listOf(7, 3, 9), 2, listOf(7, 3), listOf(9)),
            VacancyCase("more seats than waiting", listOf(7, 3), 5, listOf(7, 3), emptyList()),
            VacancyCase("empty waitlist", emptyList(), 1, emptyList(), emptyList()),
        )
        for (c in cases) {
            val list = Waitlist()
            c.joined.forEach { list.join(it) }

            val notified = list.openSeats(c.seats)

            assertEquals(c.notified, notified, c.name)
            assertEquals(c.remaining, list.waiting(), c.name)
        }
    }

    @Test
    fun `joining twice keeps the first position`() {
        val list = Waitlist()

        assertEquals(1, list.join(7))
        assertEquals(2, list.join(3))
        assertEquals(1, list.join(7))

        assertEquals(listOf<Long>(7, 3), list.waiting())
    }

    @Test
    fun `a notified user can join again at the end`() {
        val list = Waitlist()
        list.join(7)
        list.join(3)
        list.openSeats(1)

        assertEquals(2, list.join(7))
        assertEquals(listOf<Long>(3, 7), list.waiting())
    }

    @Test
    fun `seats must be positive`() {
        val list = Waitlist()

        for (seats in listOf(0, -1)) {
            assertFailsWith<IllegalArgumentException>("seats=$seats") { list.openSeats(seats) }
        }
    }
}
