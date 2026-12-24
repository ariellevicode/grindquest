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

class QuestTest {
    private val day = LocalDate.of(2026, 12, 24)
    private var clock = at(14, 32)
    private fun at(h: Int, m: Int, d: LocalDate = day) =
        LocalDateTime.of(d.year, d.month, d.dayOfMonth, h, m).toInstant(ZoneOffset.UTC).toEpochMilli()

    private fun quest(device: String = "phone", journal: Journal = MemoryJournal()) =
        Quest(journal, device, { clock }, { ZoneOffset.UTC })

    @Test fun `a new install has nothing logged and asks for goals`() {
        val today = quest().today()
        assertTrue(today.needsSetup)
        assertEquals(0, today.percent)
        assertNull(today.steps.total)
        assertEquals("No sleep data yet", today.sleep.note)
        assertEquals("0", today.water.amount)
    }

    @Test fun `logging water moves the number and the next time`() {
        val q = quest()
        q.setGoals(Goals(waterMl = 2500, glassMl = 250, wakeMin = 480, bedMin = 1365))
        q.drink()
        q.drink(500)
        val water = q.today().water
        assertEquals(750, water.ml)
        assertEquals("0.75", water.amount)
        assertEquals(3, water.glasses)
        assertTrue(water.next!! > 14 * 60 + 32)
    }

    @Test fun `undo takes back the last drink only, and only for a while`() {
        val q = quest()
        clock = at(10, 0); q.drink(300)
        clock = at(12, 0); q.drink(200)
        assertTrue(q.today().water.canUndo)
        q.undoDrink()
        assertEquals(300, q.today().water.ml)
        assertFalse(q.today().water.canUndo)
    }

    @Test fun `creatine is one tap on and one tap off`() {
        val q = quest()
        q.toggleSupplement("creatine")
        assertEquals("taken 14:32", q.today().supplements.single().note)
        q.toggleSupplement("creatine")
        assertFalse(q.today().supplements.single().taken)
        q.toggleSupplement("creatine")
        assertTrue(q.today().supplements.single().taken)
    }

    @Test fun `supplements can be added and removed without doubles`() {
        val q = quest()
        q.addSupplement("  Omega 3 ")
        q.addSupplement("omega 3")
        q.addSupplement(" ")
        assertEquals(listOf("Creatine", "Omega 3"), q.supplements.map { it.name })
        q.removeSupplement("creatine")
        assertEquals(listOf("Omega 3"), q.supplements.map { it.name })
    }

    @Test fun `midnight starts a new day and keeps the old one in the week`() {
        val q = quest()
        clock = at(23, 59); q.drink(2000); q.toggleSupplement("creatine")
        clock = at(0, 1, day.plusDays(1))
        val today = q.today()
        assertEquals(0, today.water.ml)
        assertFalse(today.supplements.single().taken)
        assertEquals(100, today.week.first { it.date == day }.percent)
        assertEquals("Sun", today.week.first().label)
        assertNull(today.week.last().percent)
    }

    @Test fun `progress averages only what is tracked`() {
        val q = quest()
        q.setGoals(Goals(waterMl = 2000, glassMl = 250, steps = 6000, sleepMin = 480))
        q.drink(1000)
        assertEquals(25, q.today().percent) // water half, creatine not yet
        q.setSteps(day, StepsDay(20_000))
        assertEquals(50, q.today().percent) // steps capped at full
        q.setNight(day, Night(at(0, 0), at(6, 30), 360))
        assertEquals(56, q.today().percent)
    }

    @Test fun `over the goal the bar is full and the number keeps counting`() {
        val q = quest()
        q.drink(2500)
        val water = q.today().water
        assertEquals("2.5", water.amount)
        assertEquals(1f, water.fraction)
        assertEquals("goal reached", water.note)
        assertTrue(q.today().coming.none { it.kind == EventKind.Water })
    }

    @Test fun `phone and watch end up the same whatever the order`() {
        val phone = quest("phone")
        val watch = quest("watch")
        phone.setGoals(Goals(waterMl = 2500))
        phone.drink(300); phone.toggleSupplement("creatine"); phone.setLook(Look.DayLine)
        clock += 1000
        watch.drink(300); watch.setLook(Look.Scoreboard)
        val fromPhone = phone.recent(7).shuffled()
        val fromWatch = watch.recent(7).shuffled()
        watch.receive(fromPhone); phone.receive(fromWatch); watch.receive(fromPhone)
        assertEquals(phone.today(), watch.today())
        assertEquals(600, phone.today().water.ml)
        assertEquals(Look.Scoreboard, phone.look)
    }

    @Test fun `connected devices follow each other without looping`() {
        val phone = quest("phone")
        val watch = quest("watch")
        lateinit var toPhone: SyncPeer
        val toWatch = SyncPeer { watch.receive(it, toPhone) }
        toPhone = SyncPeer { phone.receive(it, toWatch) }
        phone.connect(toWatch); watch.connect(toPhone)
        phone.drink(300)
        watch.undoDrink()
        assertEquals(0, phone.today().water.ml)
        watch.setLook(Look.DayLine)
        assertEquals(Look.DayLine, phone.look)
    }

    @Test fun `a device with a slow clock can still change a setting`() {
        val phone = quest("phone")
        phone.setLook(Look.DayLine)
        val watch = quest("watch")
        watch.receive(phone.recent(1))
        clock -= 60 * 60_000
        watch.setLook(Look.Scoreboard)
        phone.receive(watch.recent(1))
        assertEquals(Look.Scoreboard, phone.look)
    }

    @Test fun `what belongs to one device stays there`() {
        val phone = quest("phone")
        phone.setLocal("autostart", false)
        phone.reminderShown()
        assertTrue(phone.recent(7).isEmpty())
        val watch = quest("watch")
        watch.receive(listOf(Record("local/autostart", 5, "phone", null)))
        assertTrue(watch.local("autostart", true))
    }

    @Test fun `a snooze and a drink on one device count on the other`() {
        val phone = quest("phone")
        val pc = quest("pc")
        assertEquals(clock, phone.nextReminder())
        phone.snoozeWater()
        pc.receive(phone.recent(1))
        assertEquals(at(14, 47), pc.nextReminder())
        pc.drink()
        phone.receive(pc.recent(1))
        assertTrue(phone.nextReminder()!! >= at(15, 15))
        phone.setReminders(false)
        assertNull(phone.nextReminder())
    }

    @Test fun `when today is finished the reminder is for tomorrow morning`() {
        val q = quest()
        q.drink(5000)
        assertEquals(at(7, 0, day.plusDays(1)), q.nextReminder())
    }

    @Test fun `data survives a restart, a cut-off line and an unknown record`() {
        val file = File.createTempFile("journal", ".jsonl").also { it.delete() }
        val q = quest(journal = FileJournal(file))
        q.drink(300); q.setLook(Look.Scoreboard); q.addSupplement("אומגה 3")
        file.appendText("""{"key":"future/thing","at":1,"by":"pc","body":{"a":1}}""" + "\n")
        file.appendText("""{"key":"drink/broken","at":""")
        val again = quest(journal = FileJournal(file))
        assertEquals(300, again.today().water.ml)
        assertEquals(Look.Scoreboard, again.look)
        assertEquals("אומגה 3", again.supplements.last().name)
        again.drink(200)
        val third = quest(journal = FileJournal(file))
        assertEquals(500, third.today().water.ml)
        assertNotNull(third.recent(100_000).firstOrNull { it.key == "future/thing" })
    }

    @Test fun `a long journal is shortened without losing anything`() {
        val file = File.createTempFile("journal", ".jsonl").also { it.delete() }
        val q = quest(journal = FileJournal(file))
        repeat(500) { clock += 1; q.setLook(Look.entries[it % 3]) }
        q.drink(300)
        val again = quest(journal = FileJournal(file))
        assertEquals(q.today(), again.today())
        assertTrue(file.readLines().size < 10)
    }

    @Test fun `an unknown look means Trail`() = assertEquals(Look.Trail, Look.of("neon"))

    @Test fun `a year of logging still builds a screen quickly`() {
        val records = (0 until 365 * 12).map { i ->
            val time = clock - i * 2L * 60 * 60_000
            Record("drink/$i", time, "phone", GrindJson.encodeToJsonElement(Drink.serializer(), Drink(day.minusDays(i / 12L).toString(), 300, time)))
        }
        val q = quest(journal = MemoryJournal(records.toMutableList()))
        q.today()
        val start = System.nanoTime()
        repeat(100) { q.today() }
        val each = (System.nanoTime() - start) / 100 / 1_000_000.0
        assertTrue(each < 5, "took $each ms")
    }
}
