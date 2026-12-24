package app.grindquest.core

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.serializer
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

    /** What another device needs to catch up: all settings, and [days] days of everything else. */
    fun recent(days: Long): List<Record> {
        val since = now() - days * DAY * MINUTE
        return synchronized(this) {
            store.all.filter { !it.localOnly && (it.key.startsWith("set/") || it.at >= since) }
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
            past = past(date, sleep, supplements, drinks, minute),
            coming = coming(goals, times, minute, sleep.bedtime),
            week = week(date, goals),
        )
    }

    private fun past(date: LocalDate, sleep: SleepState, supplements: List<SupplementState>, drinks: List<Sip>, minute: Int): List<Event> {
        val events = ArrayList<Event>()
        sleep.night?.takeIf { dayOf(it.end) == date }?.let { night ->
            val note = listOfNotNull(sleep.stages, sleep.note.takeIf { sleep.stages == null }).joinToString()
            events += Event(minuteOf(night.end), EventKind.Woke, "Woke up after ${Text.hoursLong(night.asleepMin)}", note)
        }
        supplements.forEach { s -> s.takenAt?.let { events += Event(it, EventKind.Supplement, s.name) } }
        drinks.forEach { events += Event(it.minute, EventKind.Water, "Water, ${it.ml} ml") }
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

    /** Average of the day's goals, each capped at 100%. Steps and sleep only count once there is data. */
    private fun percent(day: LocalDate, goals: Goals): Int? {
        val ml = sips(day).sumOf { it.ml }
        val taken = index.taken[day].orEmpty()
        val steps = index.steps[day]
        val night = index.nights[day]
        if (ml == 0 && taken.isEmpty() && steps == null && night == null) return null
        val wanted = index.supplements.list
        val parts = buildList {
            add(ml / goals.waterMl.toDouble())
            if (wanted.isNotEmpty()) add(wanted.count { it.id in taken } / wanted.size.toDouble())
            if (steps != null) add(steps.total / goals.steps.toDouble())
            if (night != null) add(night.asleepMin / goals.sleepMin.toDouble())
        }
        return (parts.sumOf { it.coerceIn(0.0, 1.0) } / parts.size * 100 + 1e-6).toInt()
    }

    private fun sips(day: LocalDate): List<Sip> =
        index.drinks[day].orEmpty().values.map { Sip(minuteOf(it.time), it.ml) }.sortedBy { it.minute }

    // Writing

    private fun <T> write(key: String, serializer: KSerializer<T>, value: T) =
        put(key, GrindJson.encodeToJsonElement(serializer, value))

    private fun delete(key: String) = put(key, null)

    private fun put(key: String, body: kotlinx.serialization.json.JsonElement?) {
        val record = synchronized(this) {
            // A device whose clock runs behind must still be able to change what another one wrote.
            val at = maxOf(now(), (store[key]?.at ?: 0L) + 1)
            Record(key, at, device, body).also { store.merge(listOf(it)); index.add(it) }
        }
        announce(listOf(record), null)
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
                key.startsWith("steps/") -> keep(steps, key, read(StepsDay.serializer(), record))
                key.startsWith("sleep/") -> keep(nights, key, read(Night.serializer(), record))
            }
        }

        private fun <T> keep(into: HashMap<LocalDate, T>, key: String, value: T?) {
            val day = day(key.substringAfter("/")) ?: return
            if (value == null) into.remove(day) else into[day] = value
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
        const val MINUTE = 60_000L
        const val UNDO_FOR = 30 * MINUTE
        const val WIND_DOWN = 45

        fun <T> read(serializer: KSerializer<T>, record: Record): T? =
            record.body?.let { runCatching { GrindJson.decodeFromJsonElement(serializer, it) }.getOrNull() }
    }
}
