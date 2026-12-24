package app.grindquest.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SleepTest {
    private fun m(minutes: Int) = minutes * 60_000L
    private fun part(stage: Stage, from: Int, to: Int) = SleepPart(stage, m(from), m(to))

    @Test fun `time awake in bed is not sleep`() {
        val night = SleepMath.night(
            listOf(RawSleep("a", m(0), m(480), listOf(
                part(Stage.Light, 0, 240), part(Stage.Awake, 240, 270), part(Stage.Deep, 270, 340), part(Stage.Rem, 340, 480),
            ))),
        )!!
        assertEquals(450, night.asleepMin)
        assertEquals(70, night.deepMin)
        assertEquals(140, night.remMin)
        assertEquals(240, night.lightMin)
        assertEquals(30, night.awakeMin)
    }

    @Test fun `the same night from two apps counts once`() {
        val staged = RawSleep("watch", m(10), m(470), listOf(part(Stage.Light, 10, 400), part(Stage.Deep, 400, 470)))
        val plain = RawSleep("phone", m(0), m(480), emptyList())
        assertEquals(460, SleepMath.night(listOf(plain, staged))!!.asleepMin)
    }

    @Test fun `a night in two pieces is added up, a nap in the afternoon is not part of it`() {
        val night = SleepMath.night(listOf(
            RawSleep("a", m(0), m(300), emptyList()),
            RawSleep("a", m(340), m(440), emptyList()),
            RawSleep("a", m(900), m(930), emptyList()),
        ))!!
        assertEquals(400, night.asleepMin)
        assertNull(night.deepMin)
        assertEquals(m(440), night.end)
    }

    @Test fun `nothing recorded means no night`() = assertNull(SleepMath.night(emptyList()))

    @Test fun `bedtime allows for the usual time awake`() {
        val goals = Goals(sleepMin = 480, wakeMin = 420)
        assertEquals("22:45", Text.clock(SleepMath.bedtime(goals, emptyList())))
        val nights = List(3) { Night(0, m(500), 455) }
        assertEquals("22:15", Text.clock(SleepMath.bedtime(goals, nights)))
    }

    @Test fun `texts`() {
        assertEquals("1.5", Text.litres(1500))
        assertEquals("2", Text.litres(2000))
        assertEquals("0.25", Text.litres(250))
        assertEquals("0", Text.litres(0))
        assertEquals("6,240", Text.number(6240))
        assertEquals("48 min under 8:00", Text.against(432, 480))
        assertEquals("1 h 5 min over 8:00", Text.against(545, 480))
    }
}
