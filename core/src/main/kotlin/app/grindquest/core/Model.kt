package app.grindquest.core

import kotlinx.serialization.Serializable

/** Times of day are minutes after midnight. Defaults are placeholders until someone sets their own. */
@Serializable
data class Goals(
    val waterMl: Int = 2000,
    val glassMl: Int = 250,
    val steps: Int = 8000,
    val sleepMin: Int = 8 * 60,
    val wakeMin: Int = 7 * 60,
    val bedMin: Int = 23 * 60,
    /** Days a week with a workout. */
    val workouts: Int = 3,
    /** What a day of food adds up to. The rest is in grams. */
    val kcal: Int = 2000,
    val protein: Int = 100,
    val carbs: Int = 250,
    val fat: Int = 65,
) {
    /** What the three add up to in kcal, to see whether they fit [kcal]. */
    val energy: Int get() = Macros.energy(protein.toDouble(), carbs.toDouble(), fat.toDouble()).toInt()

    fun tidy() = copy(
        waterMl = waterMl.coerceIn(500, 6000),
        glassMl = glassMl.coerceIn(50, 1000),
        steps = steps.coerceIn(500, 50_000),
        sleepMin = sleepMin.coerceIn(4 * 60, 12 * 60),
        wakeMin = Math.floorMod(wakeMin, DAY),
        bedMin = Math.floorMod(bedMin, DAY),
        workouts = workouts.coerceIn(1, 7),
        kcal = kcal.coerceIn(1200, 6000),
        protein = protein.coerceIn(20, 400),
        carbs = carbs.coerceIn(20, 800),
        fat = fat.coerceIn(20, 300),
    )
}

const val DAY = 24 * 60

@Serializable
data class Supplement(val id: String, val name: String)

@Serializable
data class Supplements(val list: List<Supplement> = listOf(Supplement("creatine", "Creatine")))

/** The three looks. An id this version doesn't know falls back to Trail. */
enum class Look(val id: String, val title: String, val line: String, val home: String) {
    Trail("trail", "Trail", "Your day as a climb.", "Trail"),
    Scoreboard("scoreboard", "Scoreboard", "Huge numbers, fast to read.", "Today"),
    DayLine("dayline", "Day line", "Dark, calm, and always shows what's next.", "Day");

    companion object {
        fun of(id: String?) = entries.firstOrNull { it.id == id } ?: Trail
    }
}

@Serializable
data class Drink(val day: String, val ml: Int, val time: Long)

@Serializable
data class Taken(val day: String, val supplement: String, val time: Long)

/** Steps for one day. [halfHours] has 48 numbers when the source could split the day up. */
@Serializable
data class StepsDay(val total: Int, val halfHours: List<Int> = emptyList())

enum class Stage { Awake, Light, Deep, Rem, Asleep }

@Serializable
data class SleepPart(val stage: Stage, val start: Long, val end: Long)

/** One night, filed under the day it ended. Stage minutes are null when the source had none. */
@Serializable
data class Night(
    val start: Long,
    val end: Long,
    val asleepMin: Int,
    val deepMin: Int? = null,
    val remMin: Int? = null,
    val lightMin: Int? = null,
    val awakeMin: Int? = null,
    val parts: List<SleepPart> = emptyList(),
)
