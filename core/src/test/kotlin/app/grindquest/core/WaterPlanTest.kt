package app.grindquest.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WaterPlanTest {
    private val goals = Goals(waterMl = 2500, glassMl = 250, wakeMin = at(8, 0), bedMin = at(22, 45))
    private fun at(h: Int, m: Int) = h * 60 + m
    private fun sips(vararg minutes: Int) = minutes.map { Sip(it, 250) }

    @Test fun `spreads the whole goal from waking to well before bed`() {
        val times = WaterPlan.times(goals, emptyList(), at(6, 0))
        assertEquals(10, times.size)
        assertEquals(at(8, 0), times.first())
        assertEquals(at(21, 30), times.last())
        assertTrue(times.zipWithNext().all { (a, b) -> b - a == 90 })
    }

    @Test fun `on plan, the next glass is ninety minutes after the last`() {
        val drinks = sips(at(8, 0), at(9, 30), at(11, 0), at(12, 30), at(14, 0))
        assertEquals(listOf(at(15, 30), at(17, 0), at(18, 30), at(20, 0), at(21, 30)), WaterPlan.times(goals, drinks, at(15, 17)))
    }

    @Test fun `behind, it never squeezes glasses together to catch up`() {
        for (now in at(8, 0)..at(21, 30) step 7) {
            val times = WaterPlan.times(goals, sips(at(8, 0)), now)
            assertTrue(times.zipWithNext().all { (a, b) -> b - a >= WaterPlan.MIN_GAP - 5 }, "too close at $now: $times")
            assertTrue(times.all { it in now..at(21, 30) })
        }
        // In the evening nine glasses are left, but only a few still fit.
        assertTrue(WaterPlan.times(goals, sips(at(8, 0)), at(18, 45)).size <= 4)
    }

    @Test fun `after a lot at once it waits longer`() {
        val times = WaterPlan.times(goals, listOf(Sip(at(12, 0), 1000)), at(12, 1))
        assertEquals(at(13, 40), times.first())
    }

    @Test fun `nothing left once the goal is reached or the evening is over`() {
        assertEquals(emptyList(), WaterPlan.times(goals, listOf(Sip(at(12, 0), 2500)), at(13, 0)))
        assertEquals(emptyList(), WaterPlan.times(goals, sips(at(12, 0)), at(22, 15)))
    }

    @Test fun `a bedtime after midnight still works`() {
        val late = goals.copy(wakeMin = at(10, 0), bedMin = at(1, 0))
        val times = WaterPlan.times(late, emptyList(), at(9, 0))
        assertEquals(at(10, 0), times.first())
        assertTrue(times.last() < DAY)
    }

    @Test fun `any goal and glass gives times in order inside the day`() {
        for (water in 500..6000 step 500) for (glass in listOf(50, 150, 300, 1000)) for (now in 0 until DAY step 97) {
            val g = goals.copy(waterMl = water, glassMl = glass)
            val times = WaterPlan.times(g, listOf(Sip(at(8, 0), glass)), now)
            assertEquals(times.sorted(), times)
            assertTrue(times.all { it in now until DAY })
        }
    }

    @Test fun `an ignored reminder comes back later, a snooze sooner, a drink clears both`() {
        val drinks = sips(at(13, 15))
        val now = at(16, 0)
        assertEquals(now, Reminders.next(goals, drinks, now, null, null))
        assertEquals(at(16, 45), Reminders.next(goals, drinks, now, at(16, 0), null))
        assertEquals(at(16, 15), Reminders.next(goals, drinks, now, at(16, 0), at(16, 15)))
        val after = Reminders.next(goals, drinks + Sip(at(16, 5), 250), at(16, 6), at(16, 0), at(16, 15))!!
        assertTrue(after >= at(16, 50), "was ${Text.clock(after)}")
    }

    @Test fun `no reminders at night`() {
        assertNull(Reminders.next(goals, emptyList(), at(22, 30), null, null))
        assertNull(Reminders.next(goals, sips(at(12, 0)), at(21, 30), at(21, 25), null))
        assertEquals(at(8, 0), Reminders.next(goals, emptyList(), at(3, 0), null, null))
    }
}
