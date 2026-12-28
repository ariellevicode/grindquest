package app.grindquest.core

import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WorkoutTest {
    private val day = LocalDate.of(2026, 12, 24) // A Thursday.
    private var clock = at(17, 30)
    private fun at(h: Int, m: Int, d: LocalDate = day) =
        LocalDateTime.of(d.year, d.month, d.dayOfMonth, h, m).toInstant(ZoneOffset.UTC).toEpochMilli()

    private fun quest(device: String = "phone", journal: Journal = MemoryJournal()) = Quest(journal, device, { clock }, { ZoneOffset.UTC })
    private val upper = listOf(Plan("bench-press", 4, 8, 120), Plan("chest-supported-row", 3, 10, 90))

    private fun Quest.upper(): Routine {
        val id = makeRoutine("Upper body")
        saveRoutine(routine(id).copy(plans = upper))
        return routine(id)
    }
    private fun Quest.routine(id: String) = today().gym.routines.first { it.routine.id == id }.routine
    private fun Quest.live() = assertNotNull(today().gym.live)
    private fun seconds(s: Int) { clock += s * 1000L }

    /** The numbers of the drawings: 57.5 kg for 8, 8, 7 and 6 reps. */
    private fun Quest.lastTuesday(routine: Routine) {
        val now = clock
        clock = at(17, 30, day.minusDays(2))
        startWorkout(routine)
        listOf(8, 8, 7, 6).forEachIndexed { i, reps -> logSet("bench-press", i + 1, 57.5, reps); seconds(150) }
        finishWorkout()
        clock = now
    }

    @Test fun `a whole workout, from the first set to the week's count`() {
        val q = quest()
        val routine = q.upper()
        q.lastTuesday(routine)
        assertEquals("1 of 3 this week", q.today().gym.note)

        q.startWorkout(routine)
        var bench = q.live().now!!
        assertEquals("Bench press", bench.lift.name)
        assertEquals(listOf("57.5 × 8", "57.5 × 8", "57.5 × 7", "57.5 × 6"), bench.sets.map { it.last!!.text })
        assertEquals("57.5 × 8", bench.next!!.text) // Starts from last time's weight and the planned reps.

        q.logSet("bench-press", 1, 60.0, 8)
        assertEquals(clock + 120_000, q.restEnds())
        seconds(36)
        assertEquals("1:24", Text.timer(q.live().rest!!.left(clock), down = true))
        assertEquals("60 × 8", q.live().now!!.next!!.text) // The next set follows the one just done.
        seconds(90)
        assertNull(q.restEnds())
        (2..4).forEach { q.logSet("bench-press", it, 60.0, 8); seconds(120) }

        val live = q.live()
        assertEquals("Chest-supported row", live.now!!.lift.name)
        assertEquals("done", live.lifts[0].note)
        (1..3).forEach { q.logSet("chest-supported-row", it, 50.0, 10); seconds(60) }
        assertNull(q.live().now)
        assertNull(q.restEnds()) // Nothing left to rest for.
        q.finishWorkout()

        val gym = q.today().gym
        assertNull(gym.live)
        assertEquals("2 of 3 this week", gym.note)
        assertEquals(listOf(false, false, true, false, true, false, false), gym.days)
        val past = gym.past.first()
        assertEquals(7, past.sets)
        assertEquals("24 Dec, 11 min, 7 sets, 3,420 kg", past.note)
        assertEquals("60 × 8", gym.routines.single().items[0].last.first().text)
        assertTrue(q.today().past.any { it.kind == EventKind.Workout && it.title == "Upper body" && it.note == "7 sets" })
    }

    @Test fun `phone and watch log into the same workout, in any order`() {
        val phone = quest("phone")
        val watch = quest("watch")
        phone.connect { watch.receive(it) }
        phone.startWorkout(phone.upper())
        // Out of reach of each other: both log, both keep going.
        val apart = quest("watch2").also { it.receive(phone.recent(21)) }
        phone.logSet("bench-press", 1, 60.0, 8)
        seconds(5)
        apart.logSet("bench-press", 2, 60.0, 7)
        apart.moveRest(15)
        phone.receive(apart.recent(21))
        apart.receive(phone.recent(21))
        assertEquals(phone.today(), apart.today())
        assertEquals(2, phone.live().doneSets)
        assertEquals(clock + 135_000, phone.restEnds())
        apart.finishWorkout()
        phone.receive(apart.recent(21))
        assertNull(phone.today().gym.live)
        assertEquals(1, watch.today().gym.routines.size)
    }

    @Test fun `rest can be longer, shorter and skipped`() {
        val q = quest()
        q.startWorkout(q.upper())
        q.moveRest(15)
        assertNull(q.restEnds())
        q.logSet("bench-press", 1, 60.0, 8)
        q.moveRest(15); q.moveRest(-30)
        assertEquals(clock + 105_000, q.restEnds())
        q.skipRest()
        assertNull(q.restEnds())
        q.logSet("bench-press", 2, 60.0, 8)
        q.moveRest(-600)
        assertNull(q.restEnds())
    }

    @Test fun `a set can be changed and taken back`() {
        val q = quest()
        q.startWorkout(q.upper())
        q.logSet("bench-press", 1, 60.0, 8)
        q.skipRest()
        q.logSet("bench-press", 1, 62.5, 7)
        assertNull(q.restEnds()) // Fixing a number is not another set.
        assertEquals("62.5 × 7", q.live().lifts[0].sets[0].text)
        q.undoSet("bench-press", 1)
        assertEquals(0, q.live().doneSets)
        assertEquals("Bench press", q.live().now!!.lift.name)
    }

    @Test fun `sets and exercises can be added and dropped on the way`() {
        val q = quest()
        val routine = q.upper()
        q.startWorkout(routine)
        q.addSet("bench-press")
        assertEquals(5, q.live().lifts[0].sets.size)
        q.logSet("chest-supported-row", 1, 50.0, 10)
        assertEquals("Chest-supported row", q.live().now!!.lift.name) // Doing them in another order is fine.
        repeat(3) { q.dropSet("chest-supported-row") }
        assertEquals(listOf("bench-press"), q.live().lifts.map { it.lift.id })
        assertEquals(0, q.live().doneSets)
        q.addToWorkout(Plan("dip")); q.addToWorkout(Plan("dip"))
        assertEquals(listOf("bench-press", "dip"), q.live().lifts.map { it.lift.id })
        assertEquals(upper, q.routine(routine.id).plans) // The routine itself stays as it was.
    }

    @Test fun `an empty workout leaves nothing behind`() {
        val q = quest()
        q.startWorkout()
        assertEquals(0, q.live().allSets)
        q.finishWorkout()
        assertNull(q.today().gym.live)
        assertTrue(q.today().gym.past.isEmpty())
        q.startWorkout(q.upper())
        q.logSet("bench-press", 1, 60.0, 8)
        q.discardWorkout()
        assertTrue(q.today().gym.past.isEmpty())
        assertEquals("0 of 3 this week", q.today().gym.note)
    }

    @Test fun `starting twice keeps the workout that has sets`() {
        val q = quest()
        val routine = q.upper()
        q.startWorkout(); seconds(5)
        q.startWorkout(routine)
        assertEquals("Upper body", q.live().name)
        q.logSet("bench-press", 1, 60.0, 8); seconds(5)
        q.startWorkout()
        assertEquals(1, q.live().doneSets)
    }

    @Test fun `a forgotten workout ends by itself at its last set`() {
        val q = quest()
        q.startWorkout(q.upper())
        seconds(600)
        q.logSet("bench-press", 1, 60.0, 8)
        clock = at(23, 0)
        assertNull(q.today().gym.live)
        assertEquals(10, q.today().gym.past.single().minutes)
        assertEquals(1, q.today().gym.done)
    }

    @Test fun `two workouts on one day are one day of training`() {
        val q = quest()
        val routine = q.upper()
        repeat(2) { q.startWorkout(routine); q.logSet("bench-press", 1, 60.0, 8); seconds(60); q.finishWorkout(); seconds(60) }
        assertEquals(2, q.today().gym.past.size)
        assertEquals(1, q.today().gym.done)
        q.deleteWorkout(q.today().gym.past.first().id)
        assertEquals(1, q.today().gym.past.size)
    }

    @Test fun `an exercise typed twice is the same exercise`() {
        val q = quest()
        assertEquals("bench-press", q.lift(" bench PRESS ")!!.id)
        val own = q.lift("לחיצת חזה")!!
        assertEquals(own, q.lift("לחיצת חזה"))
        assertNull(q.lift("  "))
        q.saveLift(own.copy(gear = Gear.Dumbbell))
        assertEquals(Gear.Dumbbell, q.today().gym.own.single().gear)
    }

    @Test fun `examples always say that they are examples`() {
        val q = quest()
        assertTrue(q.today().gym.routines.isEmpty())
        assertTrue(q.today().gym.examples.isNotEmpty())
        q.today().gym.examples.forEach { example ->
            assertTrue(example.routine.name.startsWith("Example"))
            example.items.forEach { assertNotNull(Lifts[it.plan.lift]) }
        }
        val id = q.makeRoutine("Mine", q.today().gym.examples[0].routine)
        assertEquals(q.today().gym.examples[0].routine.plans, q.routine(id).plans)
        q.deleteRoutine(id)
        assertTrue(q.today().gym.routines.isEmpty())
    }

    @Test fun `a new watch learns the last numbers however old they are`() {
        val phone = quest("phone")
        phone.lastTuesday(phone.upper())
        clock = at(17, 30, day.plusDays(90))
        val watch = quest("watch").also { it.receive(phone.recent(7)) }
        watch.startWorkout(watch.today().gym.routines.single().routine)
        assertEquals("57.5 × 8", watch.live().now!!.next!!.last!!.text)
        assertTrue(phone.recent(7).none { it.key.startsWith("rest/") })
    }

    @Test fun `data from before workouts existed opens as it was`() {
        val file = File.createTempFile("grindquest", ".jsonl")
        file.writeText(
            """
            {"key":"set/goals","at":1,"by":"a","body":{"waterMl":2500,"glassMl":300,"steps":9000,"sleepMin":480,"wakeMin":420,"bedMin":1380}}
            {"key":"drink/x","at":2,"by":"a","body":{"day":"2026-12-24","ml":300,"time":$clock}}
            """.trimIndent() + "\n",
        )
        val before = file.readText()
        val q = quest(journal = FileJournal(file))
        assertEquals(300, q.today().water.ml)
        assertEquals(2500, q.goals.waterMl)
        assertEquals(3, q.goals.workouts)
        q.startWorkout(q.upper())
        q.logSet("bench-press", 1, 60.0, 8)
        assertTrue(file.readText().startsWith(before)) // Only added to.
        val again = quest(journal = FileJournal(file))
        assertEquals(q.today(), again.today())
        assertEquals(clock + 120_000, again.restEnds()) // The rest runs on through a restart.
    }

    @Test fun `plates for one side of the bar`() {
        assertEquals("20 a side", Plates.text(60.0))
        assertEquals("20 + 1.25 a side", Plates.text(62.5))
        assertEquals("empty bar", Plates.text(20.0))
        assertNull(Plates.text(15.0))
        assertNull(Plates.text(61.0))
    }

    @Test fun `words for weights and times`() {
        assertEquals("12 reps", Text.set(0.0, 12))
        assertEquals("1.25", Text.kg(1.25))
        assertEquals("100", Text.kg(100.0))
        assertEquals("1:02:09", Text.timer(3_729_000))
        assertEquals("0:01", Text.timer(1, down = true))
        assertEquals("0:00", Text.timer(-5))
    }

    @Test fun `years of training stay quick`() {
        val q = quest()
        val routine = q.upper()
        repeat(450) { i ->
            clock = at(17, 0, day.minusDays(900L - 2 * i))
            q.startWorkout(routine)
            (1..4).forEach { q.logSet("bench-press", it, 60.0, 8) }
            (1..3).forEach { q.logSet("chest-supported-row", it, 50.0, 10) }
            q.finishWorkout()
        }
        clock = at(17, 30)
        repeat(50) { q.today() }
        val start = System.nanoTime()
        repeat(100) { q.today() }
        val each = (System.nanoTime() - start) / 100 / 1e6
        assertTrue(each < 5, "today() took $each ms")
        assertFalse(q.today().gym.past.isEmpty())
    }
}
