package app.grindquest.core

import kotlin.math.ceil
import kotlin.math.max

data class Sip(val minute: Int, val ml: Int)

/**
 * When to drink what is left of today's goal.
 *
 * The body can't make use of a lot of water at once, so the plan spreads glasses evenly from waking
 * up until a while before bed. When someone is behind it spreads the rest over the time left, never
 * closer together than [MIN_GAP] minutes or faster than [MAX_PER_HOUR]. Glasses that no longer fit
 * are left out rather than squeezed in.
 */
object WaterPlan {
    const val MIN_GAP = 45
    const val MAX_PER_HOUR = 600
    const val STOP_BEFORE_BED = 75

    fun lastSipMinute(goals: Goals): Int {
        val bed = if (goals.bedMin <= goals.wakeMin) goals.bedMin + DAY else goals.bedMin
        return (bed - STOP_BEFORE_BED).coerceIn(goals.wakeMin, DAY - 5)
    }

    /** Minutes of the day for each glass still to come. The first one can be [now]. */
    fun times(goals: Goals, drinks: List<Sip>, now: Int): List<Int> {
        val left = goals.waterMl - drinks.sumOf { it.ml }
        if (left <= 0) return emptyList()
        val glasses = ceil(left / goals.glassMl.toDouble()).toInt()
        val end = lastSipMinute(goals)
        val gap = max(MIN_GAP, goals.glassMl * 60 / MAX_PER_HOUR)

        val last = drinks.maxOfOrNull { it.minute }
        val first = if (last == null) {
            max(goals.wakeMin, now)
        } else {
            val justDrunk = drinks.filter { it.minute > last - 60 }.sumOf { it.ml }
            val rest = max(gap, justDrunk * 60 / MAX_PER_HOUR)
            val spread = (end - last) / glasses
            max(max(roundTo5(last + max(spread, rest)), goals.wakeMin), now)
        }
        if (first > end) return emptyList()
        if (glasses == 1) return listOf(first)

        val step = max(gap.toDouble(), (end - first) / (glasses - 1).toDouble())
        return (0 until glasses)
            .map { if (it == 0) first else roundTo5((first + it * step).toInt()) }
            .takeWhile { it <= end }
    }

    private fun roundTo5(minute: Int) = (minute + 2) / 5 * 5
}

/** Decides when the next water reminder should appear. */
object Reminders {
    /** An ignored reminder comes back after this long, not sooner. */
    const val REPEAT = 45
    const val SNOOZE = 15

    /**
     * Minute of today for the next reminder, or null when today needs no more of them.
     * [shownAt] is when this device last showed one and [snoozedUntil] when a snooze ends.
     */
    fun next(goals: Goals, drinks: List<Sip>, now: Int, shownAt: Int?, snoozedUntil: Int?): Int? {
        val due = WaterPlan.times(goals, drinks, now).firstOrNull() ?: return null
        val lastDrink = drinks.maxOfOrNull { it.minute } ?: -1
        var at = due
        if (snoozedUntil != null && snoozedUntil > lastDrink) at = max(at, snoozedUntil)
        else if (shownAt != null && shownAt >= lastDrink) at = max(at, shownAt + REPEAT)
        return at.takeIf { it <= WaterPlan.lastSipMinute(goals) + SNOOZE }
    }
}
