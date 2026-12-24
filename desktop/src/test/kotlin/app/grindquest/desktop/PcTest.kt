package app.grindquest.desktop

import app.grindquest.core.Goals
import app.grindquest.core.Look
import app.grindquest.core.MemoryJournal
import app.grindquest.core.Quest
import java.nio.file.Files
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PcTest {
    private var clock = at(10, 0)
    private fun at(h: Int, m: Int) = LocalDate.of(2026, 12, 24).atTime(h, m).toInstant(ZoneOffset.UTC).toEpochMilli()
    private val quest = Quest(MemoryJournal(), "pc", { clock }, { ZoneOffset.UTC }).apply { setGoals(Goals()) }
    private val reminding = Reminding(quest) { clock }

    @Test fun `a reminder comes, is answered, and comes back for the next glass`() {
        reminding.check()
        assertEquals(Look.Trail, reminding.open)
        reminding.drank()
        assertNull(reminding.open)
        assertEquals(250, quest.today().water.ml)
        reminding.check()
        assertNull(reminding.open)
        clock = quest.nextReminder()!!
        reminding.check()
        assertNotNull(reminding.open)
    }

    @Test fun `an ignored reminder leaves by itself and comes back later`() {
        reminding.check()
        clock = at(10, 4)
        reminding.check()
        assertNull(reminding.open)
        clock = at(10, 44)
        reminding.check()
        assertNull(reminding.open)
        clock = at(10, 45)
        reminding.check()
        assertNotNull(reminding.open)
    }

    @Test fun `in 15 minutes means in 15 minutes`() {
        reminding.check()
        reminding.later()
        clock = at(10, 14)
        reminding.check()
        assertNull(reminding.open)
        clock = at(10, 15)
        reminding.check()
        assertNotNull(reminding.open)
    }

    @Test fun `an open reminder keeps its look and closes when the glass is logged elsewhere`() {
        reminding.check()
        quest.setLook(Look.DayLine)
        reminding.check()
        assertEquals(Look.Trail, reminding.open)
        quest.drink()
        reminding.check()
        assertNull(reminding.open)
    }

    @Test fun `a second start opens the first one instead of touching its data`() {
        val folder = Files.createTempDirectory("grindquest").toFile()
        val first = assertNotNull(Home.take(folder))
        assertFalse(first.knocked())
        assertNull(Home.take(folder))
        assertTrue(first.knocked())
        assertFalse(first.knocked())
    }
}
