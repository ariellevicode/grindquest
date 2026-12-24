package app.grindquest.core

import kotlin.math.max
import kotlin.math.min

/** A sleep session as the health store hands it over. */
data class RawSleep(val source: String, val start: Long, val end: Long, val parts: List<SleepPart>)

object SleepMath {
    private const val MINUTE = 60_000L
    private const val SAME_NIGHT = 120 * MINUTE

    /**
     * The night among the sessions that ended on one day: the longest one, and any pieces at most
     * [SAME_NIGHT] apart from it. Two apps can report the same night, so when sessions overlap only
     * the best one counts: the one with stages, then the longest.
     */
    fun night(sessions: List<RawSleep>): Night? {
        val kept = ArrayList<RawSleep>()
        val best = compareByDescending<RawSleep> { staged(it) }.thenByDescending { it.end - it.start }
        for (session in sessions.filter { it.end > it.start }.sortedWith(best)) {
            if (kept.none { it.start < session.end && session.start < it.end }) kept += session
        }
        if (kept.isEmpty()) return null
        kept.sortBy { it.start }
        var first = kept.indices.maxBy { kept[it].end - kept[it].start }
        var last = first
        while (first > 0 && kept[first].start - kept[first - 1].end <= SAME_NIGHT) first--
        while (last < kept.lastIndex && kept[last + 1].start - kept[last].end <= SAME_NIGHT) last++
        return add(kept.subList(first, last + 1))
    }

    private fun add(kept: List<RawSleep>): Night {

        val haveStages = kept.any(::staged)
        var asleep = 0L
        val byStage = LongArray(Stage.entries.size)
        for (session in kept) {
            if (session.parts.isEmpty()) {
                asleep += session.end - session.start
                continue
            }
            for (part in session.parts) {
                val length = max(0, min(part.end, session.end) - max(part.start, session.start))
                byStage[part.stage.ordinal] += length
                if (part.stage != Stage.Awake) asleep += length
            }
        }
        fun minutes(stage: Stage) = if (haveStages) (byStage[stage.ordinal] / MINUTE).toInt() else null
        return Night(
            start = kept.first().start,
            end = kept.last().end,
            asleepMin = (asleep / MINUTE).toInt(),
            deepMin = minutes(Stage.Deep),
            remMin = minutes(Stage.Rem),
            lightMin = minutes(Stage.Light),
            awakeMin = minutes(Stage.Awake),
            parts = kept.flatMap { it.parts },
        )
    }

    private fun staged(session: RawSleep) =
        session.parts.any { it.stage == Stage.Deep || it.stage == Stage.Rem || it.stage == Stage.Light }

    /** When to be in bed to reach the goal, allowing for the time usually spent awake in bed. */
    fun bedtime(goals: Goals, nights: List<Night>): Int {
        val awake = nights.mapNotNull { night ->
            val inBed = ((night.end - night.start) / MINUTE).toInt()
            (inBed - night.asleepMin).takeIf { it in 0..180 }
        }.sorted()
        val usual = if (awake.isEmpty()) 15 else awake[awake.size / 2]
        return Math.floorMod(goals.wakeMin - goals.sleepMin - usual, DAY) / 5 * 5
    }
}
