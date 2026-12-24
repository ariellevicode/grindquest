package app.grindquest.core

import java.time.LocalDate

/** Everything a home screen, watch screen or reminder shows. Looks draw this and never calculate. */
data class Today(
    val date: LocalDate,
    val minute: Int,
    val look: Look,
    val goals: Goals,
    val needsSetup: Boolean,
    val water: WaterState,
    val steps: StepsState,
    val sleep: SleepState,
    val supplements: List<SupplementState>,
    val percent: Int,
    val past: List<Event>,
    val coming: List<Event>,
    val week: List<DayMark>,
) {
    val weekday: String get() = date.dayOfWeek.name.lowercase().replaceFirstChar(Char::uppercase)
    val dateText: String get() = "${date.dayOfMonth} ${date.month.name.lowercase().replaceFirstChar(Char::uppercase)}"
    val dateShort: String get() = "${date.dayOfMonth} ${date.month.name.take(3).lowercase().replaceFirstChar(Char::uppercase)}"
    val clock: String get() = Text.clock(minute)
}

data class WaterState(
    val ml: Int,
    val goalMl: Int,
    val glassMl: Int,
    /** Planned times still to come. The first can be the current minute. */
    val coming: List<Int>,
    val drinks: List<Sip>,
    val now: Int,
    val canUndo: Boolean,
) {
    val fraction: Float get() = (ml / goalMl.toFloat()).coerceIn(0f, 1f)
    val done: Boolean get() = ml >= goalMl
    val amount: String get() = Text.litres(ml)
    val goal: String get() = Text.litres(goalMl)
    val glassesGoal: Int get() = (goalMl + glassMl - 1) / glassMl
    val glasses: Int get() = ml / glassMl
    val next: Int? get() = coming.firstOrNull()
    val add: String get() = "+$glassMl ml"

    /** Short, and never a scolding. */
    val note: String
        get() = when {
            done -> "goal reached"
            next == null -> "that's it for today"
            next!! <= now -> "time for a glass"
            else -> "next at ${Text.clock(next!!)}"
        }
}

data class StepsState(val total: Int?, val goal: Int, val halfHours: List<Int>) {
    val fraction: Float get() = ((total ?: 0) / goal.toFloat()).coerceIn(0f, 1f)
    val done: Boolean get() = (total ?: 0) >= goal
    val note: String
        get() = when {
            total == null -> "No steps yet"
            done -> "goal reached"
            else -> "${Text.number(goal - total)} to go"
        }
}

data class SleepState(
    val night: Night?,
    val goalMin: Int,
    /** The last seven nights, oldest first, ending with last night. */
    val nights: List<Pair<LocalDate, Night?>>,
    val bedtime: Int,
) {
    val fraction: Float get() = ((night?.asleepMin ?: 0) / goalMin.toFloat()).coerceIn(0f, 1f)
    val done: Boolean get() = (night?.asleepMin ?: 0) >= goalMin
    val note: String get() = night?.let { Text.against(it.asleepMin, goalMin) } ?: "No sleep data yet"
    val stages: String?
        get() = night?.deepMin?.let { deep -> "Deep ${Text.hours(deep)}, REM ${Text.hours(night.remMin ?: 0)}" }
    val average: Int? get() = nights.mapNotNull { it.second?.asleepMin }.takeIf { it.isNotEmpty() }?.average()?.toInt()
    val tip: String get() = "For ${Text.hours(goalMin)} asleep, be in bed around ${Text.clock(bedtime)}."
}

data class SupplementState(val id: String, val name: String, val takenAt: Int?) {
    val taken: Boolean get() = takenAt != null
    val note: String get() = takenAt?.let { "taken ${Text.clock(it)}" } ?: "not taken yet"
}

enum class EventKind { Woke, Supplement, Water, WindDown, Bed }

data class Event(val minute: Int, val kind: EventKind, val title: String, val note: String = "") {
    val time: String get() = Text.clock(minute)
}

/** One day on the week trail. [percent] is null for days with nothing logged and days to come. */
data class DayMark(val date: LocalDate, val label: String, val percent: Int?, val isToday: Boolean, val isAhead: Boolean)
