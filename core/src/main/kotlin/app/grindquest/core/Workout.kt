package app.grindquest.core

import kotlinx.serialization.Serializable

/** What the weight hangs on. It decides the size of one step and whether plates can be counted. */
enum class Gear(val title: String, val stepKg: Double, val startKg: Double) {
    Barbell("Barbell", 2.5, 20.0),
    Dumbbell("Dumbbell", 2.0, 10.0),
    Machine("Machine or cable", 2.5, 20.0),
    Bodyweight("Bodyweight", 2.5, 0.0),
}

@Serializable
data class Lift(val id: String, val name: String, val gear: Gear = Gear.Machine)

/** One exercise in a routine: how many sets of how many reps, with how much rest between them. */
@Serializable
data class Plan(val lift: String, val sets: Int = 3, val reps: Int = 8, val restSec: Int = 120) {
    fun tidy() = copy(sets = sets.coerceIn(1, 12), reps = reps.coerceIn(1, 50), restSec = restSec.coerceIn(0, 600))
}

@Serializable
data class Routine(val id: String, val name: String, val plans: List<Plan> = emptyList(), val made: Long = 0)

/** One workout. It carries its own copy of the plan, so changing a routine never changes history. */
@Serializable
data class Session(val name: String, val start: Long, val plans: List<Plan>, val end: Long? = null, val routine: String? = null)

/** A set gets its own record, so the phone and the watch can both log into the same workout. */
@Serializable
data class SetDone(val kg: Double, val reps: Int, val time: Long) {
    val text: String get() = Text.set(kg, reps)
}

/** The end is stored and not the time left, so it runs on through a closed app and a change of look. */
@Serializable
data class Rest(val from: Long, val until: Long) {
    fun left(now: Long): Long = (until - now).coerceAtLeast(0)
    fun fraction(now: Long): Float = if (until <= from) 0f else (left(now) / (until - from).toFloat()).coerceIn(0f, 1f)
}

/** Everything the workout screens show. */
data class GymState(
    val goal: Int,
    /** Sunday to Saturday of this week: was there a workout? */
    val days: List<Boolean>,
    val routines: List<RoutineState>,
    /** Ready-made ones to start from. They always say that they are examples. */
    val examples: List<RoutineState>,
    val live: LiveState?,
    /** Newest first. */
    val past: List<PastState>,
    /** Exercises someone added themselves. */
    val own: List<Lift>,
) {
    val done: Int get() = days.count { it }
    val fraction: Float get() = (done / goal.toFloat()).coerceIn(0f, 1f)
    val reached: Boolean get() = done >= goal
    val note: String get() = "$done of $goal this week"
    val line: String get() = "$done of $goal workouts"
}

data class RoutineState(val routine: Routine, val items: List<PlanState>, val note: String)

data class PlanState(val plan: Plan, val lift: Lift, val last: List<SetDone>) {
    /** "3 × 10, last 50 × 10" */
    val text: String get() = "${plan.sets} × ${plan.reps}" + (last.firstOrNull()?.let { ", last ${it.text}" } ?: "")
}

data class LiveState(val id: String, val name: String, val start: Long, val lifts: List<LiftState>, val rest: Rest?, val nowAt: Int) {
    val doneSets: Int get() = lifts.sumOf { lift -> lift.sets.count { it.done } }
    val allSets: Int get() = lifts.sumOf { it.sets.size }
    /** The exercise being done: the one logged last, until its sets are finished. */
    val now: LiftState? get() = lifts.getOrNull(nowAt)
}

data class LiftState(val lift: Lift, val plan: Plan, val sets: List<SetState>) {
    val next: SetState? get() = sets.firstOrNull { !it.done }
    val done: Boolean get() = next == null
    /** "3 sets, last 50 × 10", or how far it got. */
    val note: String
        get() {
            val finished = sets.count { it.done }
            return when {
                done -> "done"
                finished > 0 -> "$finished of ${sets.size} sets"
                else -> Text.sets(sets.size) + (sets.first().last?.let { ", last ${it.text}" } ?: "")
            }
        }
}

/** [kg] and [reps] are what was done, or for a set still to come what to start from. */
data class SetState(val number: Int, val kg: Double, val reps: Int, val last: SetDone?, val done: Boolean) {
    val text: String get() = Text.set(kg, reps)
}

data class PastState(val id: String, val name: String, val day: java.time.LocalDate, val minutes: Int, val lifts: List<Pair<Lift, List<SetDone>>>) {
    val sets: Int get() = lifts.sumOf { it.second.size }
    val volume: Double get() = lifts.sumOf { (_, sets) -> sets.sumOf { it.kg * it.reps } }
    val note: String
        get() = "${Text.day(day)}, ${Text.hoursLong(minutes)}, ${Text.sets(sets)}" +
            if (volume > 0) ", ${Text.number(volume.toInt())} kg" else ""
}

object Plates {
    const val BAR = 20.0
    private val sizes = listOf(25.0, 20.0, 15.0, 10.0, 5.0, 2.5, 1.25)

    /** Heaviest first, for one side of a 20 kg bar. Null when plates can't make the weight. */
    fun side(kg: Double): List<Double>? {
        var left = (kg - BAR) / 2
        if (left < 0) return null
        val found = ArrayList<Double>()
        for (size in sizes) while (left >= size - 1e-6) { found += size; left -= size }
        return found.takeIf { left < 1e-6 }
    }

    fun text(kg: Double): String? = side(kg)?.let { if (it.isEmpty()) "empty bar" else it.joinToString(" + ", transform = Text::kg) + " a side" }
}

/** Common exercises, so making a routine is mostly tapping. Anything else can be typed in. */
object Lifts {
    val groups: List<Pair<String, List<Lift>>> = listOf(
        "Chest" to list(
            "bench-press" to "Bench press" to Gear.Barbell,
            "incline-bench-press" to "Incline bench press" to Gear.Barbell,
            "dumbbell-bench-press" to "Dumbbell bench press" to Gear.Dumbbell,
            "incline-dumbbell-press" to "Incline dumbbell press" to Gear.Dumbbell,
            "chest-press" to "Chest press machine" to Gear.Machine,
            "cable-fly" to "Cable fly" to Gear.Machine,
            "dip" to "Dip" to Gear.Bodyweight,
            "push-up" to "Push-up" to Gear.Bodyweight,
        ),
        "Back" to list(
            "deadlift" to "Deadlift" to Gear.Barbell,
            "barbell-row" to "Barbell row" to Gear.Barbell,
            "dumbbell-row" to "Dumbbell row" to Gear.Dumbbell,
            "chest-supported-row" to "Chest-supported row" to Gear.Machine,
            "cable-row" to "Seated cable row" to Gear.Machine,
            "lat-pulldown" to "Lat pulldown" to Gear.Machine,
            "pull-up" to "Pull-up" to Gear.Bodyweight,
            "chin-up" to "Chin-up" to Gear.Bodyweight,
        ),
        "Legs" to list(
            "squat" to "Squat" to Gear.Barbell,
            "front-squat" to "Front squat" to Gear.Barbell,
            "romanian-deadlift" to "Romanian deadlift" to Gear.Barbell,
            "hip-thrust" to "Hip thrust" to Gear.Barbell,
            "leg-press" to "Leg press" to Gear.Machine,
            "leg-extension" to "Leg extension" to Gear.Machine,
            "leg-curl" to "Leg curl" to Gear.Machine,
            "calf-raise" to "Calf raise" to Gear.Machine,
            "split-squat" to "Bulgarian split squat" to Gear.Dumbbell,
        ),
        "Shoulders" to list(
            "overhead-press" to "Overhead press" to Gear.Barbell,
            "dumbbell-shoulder-press" to "Dumbbell shoulder press" to Gear.Dumbbell,
            "lateral-raise" to "Lateral raise" to Gear.Dumbbell,
            "rear-delt-fly" to "Rear delt fly" to Gear.Machine,
            "face-pull" to "Face pull" to Gear.Machine,
            "shrug" to "Shrug" to Gear.Dumbbell,
        ),
        "Arms" to list(
            "barbell-curl" to "Barbell curl" to Gear.Barbell,
            "dumbbell-curl" to "Dumbbell curl" to Gear.Dumbbell,
            "hammer-curl" to "Hammer curl" to Gear.Dumbbell,
            "cable-curl" to "Cable curl" to Gear.Machine,
            "triceps-pushdown" to "Triceps pushdown" to Gear.Machine,
            "skull-crusher" to "Skull crusher" to Gear.Barbell,
            "overhead-triceps" to "Overhead triceps extension" to Gear.Machine,
        ),
        "Core" to list(
            "cable-crunch" to "Cable crunch" to Gear.Machine,
            "hanging-leg-raise" to "Hanging leg raise" to Gear.Bodyweight,
            "crunch" to "Crunch" to Gear.Bodyweight,
            "back-extension" to "Back extension" to Gear.Bodyweight,
        ),
    )

    private val byId = groups.flatMap { it.second }.associateBy { it.id }
    val all: Collection<Lift> get() = byId.values
    operator fun get(id: String): Lift? = byId[id]

    val examples: List<Routine> = listOf(
        Routine("example-a", "Example: Full body A", listOf(Plan("squat"), Plan("bench-press"), Plan("cable-row", reps = 10), Plan("lateral-raise", reps = 12, restSec = 75))),
        Routine("example-b", "Example: Full body B", listOf(Plan("romanian-deadlift"), Plan("overhead-press"), Plan("lat-pulldown", reps = 10), Plan("dumbbell-curl", reps = 12, restSec = 75))),
    )

    private fun list(vararg of: Pair<Pair<String, String>, Gear>) = of.map { (name, gear) -> Lift(name.first, name.second, gear) }
}

/** The workout records, decoded once. [Quest] does the locking and the writing. */
internal class GymIndex {
    val routines = HashMap<String, Routine>()
    val own = HashMap<String, Lift>()
    val sessions = HashMap<String, Session>()
    val rests = HashMap<String, Rest>()
    /** Session, then exercise, then set number. */
    val sets = HashMap<String, HashMap<String, java.util.TreeMap<Int, SetDone>>>()
    private var newestFirst: List<Pair<String, Session>>? = null

    fun lift(id: String): Lift = own[id] ?: Lifts[id] ?: Lift(id, "Exercise")

    fun order(): List<Pair<String, Session>> =
        newestFirst ?: sessions.entries.map { it.key to it.value }.sortedByDescending { it.second.start }.also { newestFirst = it }

    fun changed() { newestFirst = null }

    private fun touched(id: String, session: Session): Long =
        maxOf(session.start, sets[id]?.values?.maxOfOrNull { lift -> lift.values.maxOfOrNull { it.time } ?: 0L } ?: 0L, rests[id]?.from ?: 0L)

    /** The workout going on. One that was forgotten ends by itself a few hours after its last set. */
    fun live(now: Long): Pair<String, Session>? = order().firstOrNull()?.takeIf { (id, s) -> s.end == null && now - touched(id, s) < FORGOTTEN }

    private fun hasSets(id: String) = sets[id]?.values?.any { it.isNotEmpty() } == true

    /** Finished workouts with at least one set, newest first, with the time each one ended. */
    fun finished(now: Long): Sequence<Triple<String, Session, Long>> {
        val live = live(now)?.first
        return order().asSequence().filter { (id, _) -> id != live && hasSets(id) }.map { (id, s) -> Triple(id, s, s.end ?: touched(id, s)) }
    }

    /** The sets of the last finished workout that had this exercise. */
    fun last(lift: String, now: Long): Map<Int, SetDone> =
        finished(now).firstNotNullOfOrNull { (id, _, _) -> sets[id]?.get(lift)?.takeIf { it.isNotEmpty() } } ?: emptyMap()

    /** The workouts that hold those last numbers, however old, so a new watch knows them too. */
    fun remembered(now: Long): Set<String> {
        val seen = HashSet<String>()
        return finished(now).filter { (id, _, _) -> sets[id].orEmpty().filterValues { it.isNotEmpty() }.keys.count(seen::add) > 0 }.mapTo(HashSet()) { it.first }
    }

    fun plan(plan: Plan, now: Long) = PlanState(plan, lift(plan.lift), last(plan.lift, now).values.toList())

    fun live(id: String, session: Session, now: Long): LiveState {
        val lifts = session.plans.map { plan ->
            val lift = lift(plan.lift)
            val done = sets[id]?.get(plan.lift).orEmpty()
            val last = last(plan.lift, now)
            val states = (1..plan.sets).map { n ->
                val here = done[n]
                val before = last[n] ?: last.values.lastOrNull()
                if (here != null) SetState(n, here.kg, here.reps, last[n], true)
                else SetState(n, (done.entries.lastOrNull { it.key < n }?.value ?: before)?.kg ?: lift.gear.startKg, plan.reps, last[n], false)
            }
            LiftState(lift, plan, states)
        }
        val latest = sets[id]?.maxByOrNull { (_, of) -> of.values.maxOfOrNull { it.time } ?: 0L }?.key
        val at = lifts.indexOfFirst { it.lift.id == latest && !it.done }.takeIf { it >= 0 } ?: lifts.indexOfFirst { !it.done }
        return LiveState(id, session.name, session.start, lifts, rests[id], at)
    }

    companion object { const val FORGOTTEN = 4 * 60 * 60_000L }
}

/** The clock a running timer reads. */
val systemClock: () -> Long = System::currentTimeMillis
