package app.grindquest.core

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.JsonElement
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Somewhere else the same data lives. The phone and the watch are peers of each other today; an
 * online store for the PC plugs in here later. Records can arrive twice or late without harm.
 */
fun interface SyncPeer {
    fun push(records: List<Record>)
}

/** The app itself, without any screen: every action, and the state all three looks draw. */
class Quest(
    journal: Journal,
    private val device: String,
    private val now: () -> Long = System::currentTimeMillis,
    private val zone: () -> ZoneId = ZoneId::systemDefault,
) {
    private val store = RecordStore(journal)
    private val index = Index()
    private val peers = CopyOnWriteArrayList<SyncPeer>()
    private val listeners = CopyOnWriteArrayList<() -> Unit>()
    private val changes = MutableStateFlow(0L)

    /** Goes up by one after every change, so screens and reminders know to look again. */
    val revision: StateFlow<Long> get() = changes

    init {
        store.all.forEach(index::add)
    }

    // Actions

    fun drink(ml: Int = goals.glassMl) {
        val at = now()
        write("drink/${UUID.randomUUID()}", Drink.serializer(), Drink(dayOf(at).toString(), ml, at))
    }

    /** Takes back the latest drink of today, wherever it was logged. */
    fun undoDrink() {
        val key = synchronized(this) { index.lastDrink(dayOf(now())) } ?: return
        delete(key)
    }

    fun toggleSupplement(id: String) {
        val at = now()
        val day = dayOf(at).toString()
        val key = "taken/$day/$id"
        val taken = synchronized(this) { store[key]?.body != null }
        if (taken) delete(key) else write(key, Taken.serializer(), Taken(day, id, at))
    }

    fun setLook(look: Look) = write(LOOK, String.serializer(), look.id)

    fun setGoals(goals: Goals) = write(GOALS, Goals.serializer(), goals.tidy())

    fun addSupplement(name: String) {
        val clean = name.trim().take(40)
        if (clean.isEmpty() || supplements.any { it.name.equals(clean, ignoreCase = true) }) return
        write(SUPPLEMENTS, Supplements.serializer(), Supplements(supplements + Supplement(UUID.randomUUID().toString().take(8), clean)))
    }

    fun removeSupplement(id: String) =
        write(SUPPLEMENTS, Supplements.serializer(), Supplements(supplements.filter { it.id != id }))

    fun setReminders(on: Boolean) = write(REMINDERS, Boolean.serializer(), on)

    fun snoozeWater() = write(SNOOZE, Long.serializer(), now() + Reminders.SNOOZE * MINUTE)

    fun reminderShown() = write(SHOWN, Long.serializer(), now())

    fun setSteps(day: LocalDate, steps: StepsDay) {
        val old = synchronized(this) { index.steps[day] }
        if (old != steps) write("steps/$day", StepsDay.serializer(), steps)
    }

    fun setNight(day: LocalDate, night: Night) {
        val old = synchronized(this) { index.nights[day] }
        if (old != night) write("sleep/$day", Night.serializer(), night)
    }

    // Workouts

    /** Adds a routine or replaces the one with the same id. Every exercise is in it once. */
    fun saveRoutine(routine: Routine) {
        val clean = routine.copy(
            name = routine.name.trim().take(40).ifEmpty { "Routine" },
            plans = routine.plans.distinctBy { it.lift }.take(30).map { it.tidy() },
            made = if (routine.made == 0L) now() else routine.made,
        )
        write("$ROUTINE${clean.id}", Routine.serializer(), clean)
    }

    /** A new routine, empty or copied from [from]. Returns its id. */
    fun makeRoutine(name: String, from: Routine? = null): String {
        val id = UUID.randomUUID().toString().take(8)
        saveRoutine(Routine(id, name, from?.plans.orEmpty()))
        return id
    }

    fun deleteRoutine(id: String) = delete("$ROUTINE$id")

    /** The exercise with this name, made if nobody has used it before. */
    fun lift(name: String): Lift? {
        val clean = name.trim().take(40)
        if (clean.isEmpty()) return null
        val known = synchronized(this) { index.gym.own.values.toList() } + Lifts.all
        return known.firstOrNull { it.name.equals(clean, ignoreCase = true) }
            ?: Lift(UUID.randomUUID().toString().take(8), clean).also(::saveLift)
    }

    fun saveLift(lift: Lift) = write("$LIFT${lift.id}", Lift.serializer(), lift)

    /** Starts a workout. One that is going on stays, unless nothing was logged in it yet. */
    fun startWorkout(routine: Routine? = null) {
        val at = now()
        val old = synchronized(this) { index.gym.live(at) }
        if (old != null) {
            if (synchronized(this) { index.gym.sets[old.first].orEmpty().values.any { it.isNotEmpty() } }) return
            deleteWorkout(old.first)
        }
        val session = Session(routine?.name ?: "Workout", at, routine?.plans.orEmpty(), routine = routine?.id)
        write("$SESSION${UUID.randomUUID().toString().take(12)}", Session.serializer(), session)
    }

    /** Logs set [number] and starts the rest. Changing a set that was already logged starts none. */
    fun logSet(lift: String, number: Int, kg: Double, reps: Int) = live { id, session ->
        val at = now()
        val old = index.gym.sets[id]?.get(lift)?.get(number)
        val done = SetDone(kg.coerceIn(0.0, 1000.0), reps.coerceIn(0, 200), old?.time ?: at)
        val total = session.plans.sumOf { it.sets }
        val logged = index.gym.sets[id].orEmpty().values.sumOf { it.size }
        val rest = session.plans.firstOrNull { it.lift == lift }?.restSec ?: 0
        buildList {
            add(body("$SET$id/$lift/$number", SetDone.serializer(), done))
            if (old == null) add(body("$REST$id", Rest.serializer(), Rest(at, if (logged + 1 >= total) at else at + rest * 1000L)))
        }
    }

    fun undoSet(lift: String, number: Int) = live { id, _ ->
        if (index.gym.sets[id]?.get(lift)?.get(number) == null) emptyList()
        else listOf("$SET$id/$lift/$number" to null, body("$REST$id", Rest.serializer(), now().let { Rest(it, it) }))
    }

    fun addSet(lift: String) = replan { plans -> plans.map { if (it.lift == lift) it.copy(sets = it.sets + 1).tidy() else it } }

    /** Takes the last set off an exercise, also when it was already logged. Without sets it's gone. */
    fun dropSet(lift: String) = live { id, session ->
        val plan = session.plans.firstOrNull { it.lift == lift } ?: return@live emptyList()
        val plans = if (plan.sets > 1) session.plans.map { if (it.lift == lift) it.copy(sets = it.sets - 1) else it } else session.plans - plan
        buildList {
            add(body("$SESSION$id", Session.serializer(), session.copy(plans = plans)))
            if (index.gym.sets[id]?.get(lift)?.get(plan.sets) != null) add("$SET$id/$lift/${plan.sets}" to null)
        }
    }

    fun addToWorkout(plan: Plan) = replan { plans -> if (plans.any { it.lift == plan.lift }) plans else plans + plan.tidy() }

    private fun replan(change: (List<Plan>) -> List<Plan>) = live { id, session ->
        listOf(body("$SESSION$id", Session.serializer(), session.copy(plans = change(session.plans))))
    }

    /** A little more or less rest. Below zero it simply ends. */
    fun moveRest(seconds: Int) = live { id, _ ->
        val at = now()
        val rest = index.gym.rests[id]?.takeIf { it.until > at } ?: return@live emptyList()
        val until = (rest.until + seconds * 1000L).coerceAtLeast(at)
        listOf(body("$REST$id", Rest.serializer(), Rest(rest.from, until)))
    }

    fun skipRest() = live { id, _ ->
        val at = now()
        val rest = index.gym.rests[id]?.takeIf { it.until > at } ?: return@live emptyList()
        listOf(body("$REST$id", Rest.serializer(), rest.copy(until = at)))
    }

    /** Sets that weren't done are left out of history. A workout without any set isn't kept. */
    fun finishWorkout() = live { id, session ->
        if (index.gym.sets[id].orEmpty().values.all { it.isEmpty() }) wipe(id)
        else listOf(body("$SESSION$id", Session.serializer(), session.copy(end = now())), body("$REST$id", Rest.serializer(), now().let { Rest(it, it) }))
    }

    fun discardWorkout() = live { id, _ -> wipe(id) }

    fun deleteWorkout(id: String) {
        synchronized(this) { putAll(wipe(id)) }.let { announce(it, null) }
    }

    private fun wipe(id: String): List<Pair<String, JsonElement?>> =
        listOf("$SESSION$id" to null) + store.all.filter { it.body != null && (it.key.startsWith("$SET$id/") || it.key == "$REST$id") }.map { it.key to null }

    /** Changes the workout going on in one go; nothing happens when there is none. */
    private fun live(change: (String, Session) -> List<Pair<String, JsonElement?>>) {
        val records = synchronized(this) {
            val (id, session) = index.gym.live(now()) ?: return
            putAll(change(id, session))
        }
        if (records.isNotEmpty()) announce(records, null)
    }

    /** When the rest going on ends, or null when nobody is resting. */
    fun restEnds(): Long? = synchronized(this) {
        val at = now()
        index.gym.live(at)?.let { index.gym.rests[it.first] }?.until?.takeIf { it > at }
    }

    // Food

    /** Logs food now, or on another [day] at the usual time of that meal. */
    fun eat(what: List<Helping>, slot: Slot? = null, day: LocalDate? = null) {
        val at = now()
        val date = day ?: dayOf(at)
        val part = slot ?: Slot.at(minuteOf(at))
        // Two things logged at once keep their order.
        val last = synchronized(this) { index.food.on(date).lastOrNull()?.second?.time ?: 0L }
        val time = (if (date == dayOf(at)) at else millis(date, part.usual)).let { if (last - it in 0 until MINUTE) last + 1 else it }
        val eaten = what.filter { it.grams > 0 }.mapIndexed { i, helping -> Eaten(date.toString(), part, time + i, newest(helping).tidy()) }
        if (eaten.isEmpty()) return
        // What was logged with one tap can be told apart later, so that one tap can take it back.
        val tap = UUID.randomUUID().toString()
        val records = synchronized(this) { putAll(eaten.mapIndexed { i, it -> body(if (eaten.size == 1) "$EATEN$tap" else "$EATEN$tap$WITH$i", Eaten.serializer(), it) }) }
        announce(records, null)
    }

    /** A food whose numbers were put right since is logged with the right ones. */
    private fun newest(helping: Helping): Helping {
        val kept = synchronized(this) { index.food.foods[helping.food.id] } ?: return helping
        return if (kept.weighed == helping.food.weighed) helping.copy(food = kept) else helping
    }

    fun eat(what: Helping, slot: Slot? = null, day: LocalDate? = null) = eat(listOf(what), slot, day)

    fun changeEaten(id: String, what: Helping, slot: Slot) {
        if (what.grams <= 0) return removeEaten(id)
        val old = synchronized(this) { index.food.eaten(id) } ?: return
        write("$EATEN$id", Eaten.serializer(), old.copy(what = what.tidy(), slot = slot))
    }

    fun removeEaten(id: String) = delete("$EATEN$id")

    /** Takes back what the latest tap logged. */
    fun undoEaten() = today().food.undo.forEach { removeEaten(it.id) }

    /** Keeps a food that was scanned or typed in, on every device. Returns it as it was kept. */
    fun saveFood(food: Food): Food {
        val code = food.barcode?.let(Barcode::clean)
        val id = food.id.ifEmpty { code?.let { "code-$it" } ?: UUID.randomUUID().toString().take(8) }
        val clean = food.tidy().copy(id = id, barcode = code, made = if (food.made == 0L) now() else food.made)
        write("$FOOD$id", Food.serializer(), clean)
        return clean
    }

    /** What was already eaten stays as it was. */
    fun removeFood(id: String) = delete("$FOOD$id")

    fun food(barcode: String): Food? {
        val code = Barcode.clean(barcode) ?: return null
        return synchronized(this) { index.food.foods.values.firstOrNull { it.barcode == code } }
    }

    /** Returns the id it is kept under. */
    fun saveMeal(name: String, items: List<Helping>, id: String? = null): String {
        val key = id ?: UUID.randomUUID().toString().take(8)
        val made = synchronized(this) { index.food.meals[key]?.made } ?: now()
        val meal = SavedMeal(key, name.trim().take(40).ifEmpty { "Meal" }, items.take(30).map { it.tidy() }, made)
        if (items.isNotEmpty()) write("$MEAL$key", SavedMeal.serializer(), meal)
        return key
    }

    fun removeMeal(id: String) = delete("$MEAL$id")

    /** A yes or no that belongs to this device alone, like starting with Windows. */
    fun setLocal(name: String, on: Boolean) = write("${Record.LOCAL}$name", Boolean.serializer(), on)

    fun local(name: String, default: Boolean): Boolean =
        synchronized(this) { store["${Record.LOCAL}$name"]?.let { read(Boolean.serializer(), it) } } ?: default

    // Settings

    val goals: Goals get() = synchronized(this) { index.goals ?: Goals() }
    val look: Look get() = synchronized(this) { Look.of(index.look) }
    val supplements: List<Supplement> get() = synchronized(this) { index.supplements.list }
    val remindersOn: Boolean get() = synchronized(this) { index.reminders }

    // Sync

    fun connect(peer: SyncPeer) { peers += peer }

    fun onChange(listener: () -> Unit) { listeners += listener }

    /** Takes in what another device sent, and passes anything new on to the other peers. */
    fun receive(records: List<Record>, from: SyncPeer? = null): Boolean {
        val accepted = synchronized(this) {
            store.merge(records.filterNot { it.localOnly }).onEach(index::add)
        }
        if (accepted.isNotEmpty()) announce(accepted, from)
        return accepted.isNotEmpty()
    }

    /** What another device needs to catch up: all settings, the last numbers of every lift, and [days] days of everything else. */
    fun recent(days: Long): List<Record> {
        val since = now() - days * DAY * MINUTE
        return synchronized(this) {
            val kept = index.gym.remembered(now())
            fun lastNumbers(key: String) = (key.startsWith(SESSION) || key.startsWith(SET)) && key.split("/")[1] in kept
            store.all.filter { !it.localOnly && (it.key.startsWith("set/") || it.at >= since || lastNumbers(it.key)) }
                .sortedByDescending { it.at }
        }
    }

    // State

    /** When the next water reminder should appear, or null when it's off or today is finished. */
    fun nextReminder(): Long? = synchronized(this) {
        if (!index.reminders) return null
        val at = now()
        val today = dayOf(at)
        val found = Reminders.next(
            goals = index.goals ?: Goals(),
            drinks = sips(today),
            now = minuteOf(at),
            shownAt = index.shown?.takeIf { dayOf(it) == today }?.let(::minuteOf),
            snoozedUntil = index.snooze?.takeIf { dayOf(it) == today }?.let(::minuteOf),
        )
        if (found != null) millis(today, found) else millis(today.plusDays(1), (index.goals ?: Goals()).wakeMin)
    }

    fun today(): Today = synchronized(this) {
        val at = now()
        val date = dayOf(at)
        val minute = minuteOf(at)
        val goals = index.goals ?: Goals()
        val drinks = sips(date)
        val times = WaterPlan.times(goals, drinks, minute)
        val lastDrinkAt = index.lastDrink(date)?.let { index.drinks[date]?.get(it)?.time }
        val water = WaterState(
            ml = drinks.sumOf { it.ml },
            goalMl = goals.waterMl,
            glassMl = goals.glassMl,
            coming = times,
            drinks = drinks,
            now = minute,
            canUndo = lastDrinkAt != null && at - lastDrinkAt < UNDO_FOR,
        )
        val stepsDay = index.steps[date]
        val steps = StepsState(stepsDay?.total, goals.steps, stepsDay?.halfHours.orEmpty())
        val nights = (6L downTo 0L).map { date.minusDays(it) }.map { it to index.nights[it] }
        val sleep = SleepState(index.nights[date], goals.sleepMin, nights, SleepMath.bedtime(goals, nights.mapNotNull { it.second }))
        val taken = index.taken[date].orEmpty()
        val supplements = index.supplements.list.map { s ->
            SupplementState(s.id, s.name, taken[s.id]?.let { minuteOf(it.time) })
        }
        Today(
            date = date,
            minute = minute,
            look = Look.of(index.look),
            goals = goals,
            needsSetup = index.goals == null,
            water = water,
            steps = steps,
            sleep = sleep,
            supplements = supplements,
            percent = percent(date, goals) ?: 0,
            past = past(date, sleep, supplements, drinks, minute, at),
            coming = coming(goals, times, minute, sleep.bedtime),
            week = week(date, goals),
            gym = gym(date, goals, at),
            food = food(date, goals, minute, at),
        )
    }

    private fun food(date: LocalDate, goals: Goals, minute: Int, at: Long): FoodState {
        val food = index.food
        val days = (6L downTo 0L).map { back ->
            val day = date.minusDays(back)
            val label = when (back) {
                0L -> "Today"
                1L -> "Yesterday"
                else -> "${day.dayOfWeek.name.take(3).lowercase().replaceFirstChar(Char::uppercase)} ${Text.day(day)}"
            }
            FoodDay(day, label, food.on(day).map { (id, eaten) -> Eating(id, eaten.slot, minuteOf(eaten.time), eaten.what) }, goals)
        }
        return FoodState(
            days = days,
            meals = food.meals.values.sortedBy { it.made },
            saved = food.foods.values.sortedByDescending { it.made },
            recent = food.recent(),
            slot = Slot.at(minute),
            undo = food.on(date).lastOrNull()?.takeIf { at - it.second.time < UNDO_FOR }?.let { (last, _) ->
                food.on(date).filter { (id, _) -> id.substringBefore(WITH) == last.substringBefore(WITH) }.map { (id, eaten) -> Eating(id, eaten.slot, minuteOf(eaten.time), eaten.what) }
            }.orEmpty(),
        )
    }

    private fun gym(date: LocalDate, goals: Goals, at: Long): GymState {
        val gym = index.gym
        val start = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.SUNDAY))
        val finished = gym.finished(at).toList()
        val trained = finished.mapTo(HashSet()) { dayOf(it.third) }
        fun state(routine: Routine): RoutineState {
            val last = finished.firstOrNull { it.second.routine == routine.id }?.third
            val count = routine.plans.size
            val note = (if (count == 1) "1 exercise" else "$count exercises") + (last?.let { ", last ${Text.day(dayOf(it))}" } ?: "")
            return RoutineState(routine, routine.plans.map { gym.plan(it, at) }, note)
        }
        return GymState(
            goal = goals.workouts,
            days = (0L..6L).map { start.plusDays(it) in trained },
            routines = gym.routines.values.sortedBy { it.made }.map(::state),
            examples = Lifts.examples.map(::state),
            live = gym.live(at)?.let { (id, session) -> gym.live(id, session, at) },
            past = finished.take(PAST).map { (id, session, end) ->
                val sets = gym.sets[id].orEmpty()
                val order = session.plans.map { it.lift } + sets.keys.filter { lift -> session.plans.none { it.lift == lift } }
                PastState(
                    id, session.name, dayOf(end), ((end - session.start) / MINUTE).toInt().coerceAtLeast(1),
                    order.mapNotNull { lift -> sets[lift]?.takeIf { it.isNotEmpty() }?.let { gym.lift(lift) to it.values.toList() } },
                )
            },
            own = gym.own.values.sortedBy { it.name.lowercase() },
        )
    }

    private fun past(date: LocalDate, sleep: SleepState, supplements: List<SupplementState>, drinks: List<Sip>, minute: Int, at: Long): List<Event> {
        val events = ArrayList<Event>()
        index.gym.finished(at).takeWhile { dayOf(it.second.start) >= date.minusDays(1) }.filter { dayOf(it.third) == date }.forEach { (id, session, end) ->
            events += Event(minuteOf(end), EventKind.Workout, session.name, Text.sets(index.gym.sets[id].orEmpty().values.sumOf { it.size }))
        }
        sleep.night?.takeIf { dayOf(it.end) == date }?.let { night ->
            val note = listOfNotNull(sleep.stages, sleep.note.takeIf { sleep.stages == null }).joinToString()
            events += Event(minuteOf(night.end), EventKind.Woke, "Woke up after ${Text.hoursLong(night.asleepMin)}", note)
        }
        supplements.forEach { s -> s.takenAt?.let { events += Event(it, EventKind.Supplement, s.name) } }
        drinks.forEach { events += Event(it.minute, EventKind.Water, "Water, ${it.ml} ml") }
        index.food.on(date).groupBy { it.second.slot }.forEach { (slot, eaten) ->
            val state = SlotState(slot, eaten.map { (id, e) -> Eating(id, slot, minuteOf(e.time), e.what) })
            events += Event(state.eaten.first().minute, EventKind.Food, "${slot.title}, ${Text.number(state.kcal)} kcal", state.names)
        }
        return events.filter { it.minute <= minute }.sortedBy { it.minute }
    }

    private fun coming(goals: Goals, times: List<Int>, minute: Int, bedtime: Int): List<Event> {
        val events = times.mapTo(ArrayList()) { Event(it, EventKind.Water, "Water, ${goals.glassMl} ml") }
        val bed = if (bedtime < goals.wakeMin) bedtime + DAY else bedtime
        if (bed - WIND_DOWN > minute) events += Event(bed - WIND_DOWN, EventKind.WindDown, "Wind down")
        if (bed > minute) events += Event(bed, EventKind.Bed, "In bed", "to sleep ${Text.hours(goals.sleepMin)}")
        return events.sortedBy { it.minute }
    }

    private fun week(date: LocalDate, goals: Goals): List<DayMark> {
        val start = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.SUNDAY))
        return (0L..6L).map { start.plusDays(it) }.map { day ->
            DayMark(
                date = day,
                label = day.dayOfWeek.name.take(3).lowercase().replaceFirstChar(Char::uppercase),
                percent = if (day > date) null else percent(day, goals),
                isToday = day == date,
                isAhead = day > date,
            )
        }
    }

    /**
     * Average of the day's goals, each capped at 100%. Steps and sleep only count once there is data.
     * Food counts by its protein, so that eating more never looks like doing better.
     */
    private fun percent(day: LocalDate, goals: Goals): Int? {
        val ml = sips(day).sumOf { it.ml }
        val taken = index.taken[day].orEmpty()
        val steps = index.steps[day]
        val night = index.nights[day]
        val eaten = index.food.on(day)
        if (ml == 0 && taken.isEmpty() && steps == null && night == null && eaten.isEmpty()) return null
        val wanted = index.supplements.list
        val parts = buildList {
            add(ml / goals.waterMl.toDouble())
            if (wanted.isNotEmpty()) add(wanted.count { it.id in taken } / wanted.size.toDouble())
            if (steps != null) add(steps.total / goals.steps.toDouble())
            if (night != null) add(night.asleepMin / goals.sleepMin.toDouble())
            if (index.food.counts(day)) add(eaten.sumOf { it.second.what.macros.protein } / goals.protein)
        }
        return (parts.sumOf { it.coerceIn(0.0, 1.0) } / parts.size * 100 + 1e-6).toInt()
    }

    private fun sips(day: LocalDate): List<Sip> =
        index.drinks[day].orEmpty().values.map { Sip(minuteOf(it.time), it.ml) }.sortedBy { it.minute }

    // Writing

    private fun <T> write(key: String, serializer: KSerializer<T>, value: T) =
        put(key, GrindJson.encodeToJsonElement(serializer, value))

    private fun delete(key: String) = put(key, null)

    private fun <T> body(key: String, serializer: KSerializer<T>, value: T): Pair<String, JsonElement?> =
        key to GrindJson.encodeToJsonElement(serializer, value)

    private fun put(key: String, body: JsonElement?) =
        announce(synchronized(this) { putAll(listOf(key to body)) }, null)

    /** Only inside the lock. The caller announces the result once it has let go. */
    private fun putAll(bodies: List<Pair<String, JsonElement?>>): List<Record> {
        val records = bodies.map { (key, body) ->
            // A device whose clock runs behind must still be able to change what another one wrote.
            Record(key, maxOf(now(), (store[key]?.at ?: 0L) + 1), device, body)
        }
        store.merge(records)
        records.forEach(index::add)
        return records
    }

    private fun announce(records: List<Record>, from: SyncPeer?) {
        changes.value += 1
        listeners.forEach { it() }
        val shared = records.filterNot { it.localOnly }
        if (shared.isNotEmpty()) peers.forEach { if (it !== from) it.push(shared) }
    }

    private fun dayOf(at: Long): LocalDate = local(at).toLocalDate()
    private fun minuteOf(at: Long): Int = local(at).let { it.hour * 60 + it.minute }
    private fun local(at: Long): LocalDateTime = LocalDateTime.ofInstant(Instant.ofEpochMilli(at), zone())
    private fun millis(day: LocalDate, minute: Int): Long =
        day.atStartOfDay().plusMinutes(minute.toLong()).atZone(zone()).toInstant().toEpochMilli()

    /** Records decoded once, so building a screen never parses the whole history. */
    private class Index {
        var goals: Goals? = null
        var look: String? = null
        var supplements = Supplements()
        var reminders = true
        var snooze: Long? = null
        var shown: Long? = null
        val drinks = HashMap<LocalDate, HashMap<String, Drink>>()
        val taken = HashMap<LocalDate, HashMap<String, Taken>>()
        val steps = HashMap<LocalDate, StepsDay>()
        val nights = HashMap<LocalDate, Night>()
        val gym = GymIndex()
        val food = FoodIndex()
        private val drinkDay = HashMap<String, LocalDate>()

        fun lastDrink(day: LocalDate): String? = drinks[day]?.maxByOrNull { it.value.time }?.key

        fun add(record: Record) {
            val key = record.key
            when {
                key == GOALS -> goals = read(Goals.serializer(), record)?.tidy()
                key == LOOK -> look = read(String.serializer(), record)
                key == SUPPLEMENTS -> supplements = read(Supplements.serializer(), record) ?: Supplements()
                key == REMINDERS -> reminders = read(Boolean.serializer(), record) ?: true
                key == SNOOZE -> snooze = read(Long.serializer(), record)
                key == SHOWN -> shown = read(Long.serializer(), record)
                key.startsWith("drink/") -> {
                    drinkDay.remove(key)?.let { drinks[it]?.remove(key) }
                    val drink = read(Drink.serializer(), record) ?: return
                    val day = day(drink.day) ?: return
                    drinks.getOrPut(day, ::HashMap)[key] = drink
                    drinkDay[key] = day
                }
                key.startsWith("taken/") -> {
                    val parts = key.split("/", limit = 3)
                    val day = parts.getOrNull(1)?.let(::day) ?: return
                    val id = parts.getOrNull(2) ?: return
                    val value = read(Taken.serializer(), record)
                    if (value == null) taken[day]?.remove(id) else taken.getOrPut(day, ::HashMap)[id] = value
                }
                key.startsWith(ROUTINE) -> keep(gym.routines, key.removePrefix(ROUTINE), read(Routine.serializer(), record))
                key.startsWith(LIFT) -> keep(gym.own, key.removePrefix(LIFT), read(Lift.serializer(), record))
                key.startsWith(SESSION) -> { keep(gym.sessions, key.removePrefix(SESSION), read(Session.serializer(), record)); gym.changed() }
                key.startsWith(REST) -> keep(gym.rests, key.removePrefix(REST), read(Rest.serializer(), record))
                key.startsWith(SET) -> {
                    val (session, lift, number) = key.removePrefix(SET).split("/").takeIf { it.size == 3 } ?: return
                    val sets = gym.sets.getOrPut(session, ::HashMap).getOrPut(lift) { java.util.TreeMap() }
                    keep(sets, number.toIntOrNull() ?: return, read(SetDone.serializer(), record))
                }
                key.startsWith(EATEN) -> food.keep(key.removePrefix(EATEN), read(Eaten.serializer(), record))
                key.startsWith(FOOD) -> keep(food.foods, key.removePrefix(FOOD), read(Food.serializer(), record))
                key.startsWith(MEAL) -> keep(food.meals, key.removePrefix(MEAL), read(SavedMeal.serializer(), record))
                key.startsWith("steps/") -> keep(steps, key, read(StepsDay.serializer(), record))
                key.startsWith("sleep/") -> keep(nights, key, read(Night.serializer(), record))
            }
        }

        private fun <T> keep(into: HashMap<LocalDate, T>, key: String, value: T?) {
            keep(into, day(key.substringAfter("/")) ?: return, value)
        }

        private fun <K, T> keep(into: MutableMap<K, T>, key: K, value: T?) {
            if (value == null) into.remove(key) else into[key] = value
        }

        private fun day(text: String) = runCatching { LocalDate.parse(text) }.getOrNull()
    }

    private companion object {
        const val GOALS = "set/goals"
        const val LOOK = "set/look"
        const val SUPPLEMENTS = "set/supplements"
        const val REMINDERS = "set/reminders"
        const val SNOOZE = "set/snooze"
        const val SHOWN = "local/shown"
        const val ROUTINE = "set/routine/"
        const val LIFT = "set/lift/"
        const val SESSION = "gym/"
        const val SET = "rep/"
        const val REST = "rest/"
        const val EATEN = "eaten/"
        const val FOOD = "set/food/"
        const val MEAL = "set/meal/"
        const val PAST = 30
        const val MINUTE = 60_000L
        const val WITH = "+"
        const val UNDO_FOR = 30 * MINUTE
        const val WIND_DOWN = 45

        fun <T> read(serializer: KSerializer<T>, record: Record): T? =
            record.body?.let { runCatching { GrindJson.decodeFromJsonElement(serializer, it) }.getOrNull() }
    }
}
