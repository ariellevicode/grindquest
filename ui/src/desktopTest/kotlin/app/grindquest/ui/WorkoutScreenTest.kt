package app.grindquest.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.grindquest.core.Look
import java.time.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Whole workouts by pressing what is on the screen, in every look on every device. */
class WorkoutScreenTest : ScreenTest(LocalTime.of(17, 0)) {
    private val gym get() = quest.today().gym

    @Test fun `trail on a phone`() = phone(Look.Trail)
    @Test fun `scoreboard on a phone`() = phone(Look.Scoreboard)
    @Test fun `day line on a phone`() = phone(Look.DayLine)
    @Test fun `trail on a PC`() = pc(Look.Trail)
    @Test fun `scoreboard on a PC`() = pc(Look.Scoreboard)
    @Test fun `day line on a PC`() = pc(Look.DayLine)
    @Test fun `trail on a watch`() = watch(Look.Trail)
    @Test fun `scoreboard on a watch`() = watch(Look.Scoreboard)
    @Test fun `day line on a watch`() = watch(Look.DayLine)

    @Test fun `a routine is made, changed and started on the phone`() {
        show(Tab.Workout, 360.dp * 0.9f, 800.dp * 0.9f) { state, actions -> PhoneApp(state, actions, {}) }
        press("New routine")
        compose.onNode(hasSetTextAction()).performTextReplacement("Pull day")
        press("Add exercise")
        pressBeside("Pull-up", "Add")
        pressBeside("Barbell row", "Add")
        press("Done")
        pressBeside("Barbell row", "Change")
        press(hasContentDescription("More: Sets"))
        press("Done")
        val routine = gym.routines.single().routine
        assertEquals("Pull day", routine.name)
        assertEquals(listOf("pull-up" to 3, "barbell-row" to 4), routine.plans.map { it.lift to it.sets })
        press("Start")
        assertEquals(listOf(3, 4), assertNotNull(gym.live).lifts.map { it.sets.size })
        // Thrown away only with a second press.
        press("Discard workout")
        assertNotNull(gym.live)
        press("Tap to throw it away")
        assertNull(gym.live)
        assertTrue(gym.past.isEmpty())
    }

    private fun phone(look: Look) = workout(look, 360.dp * 0.9f, 800.dp * 0.9f) { state, actions -> PhoneApp(state, actions, {}) }
    private fun pc(look: Look) = workout(look, 1000.dp, 556.dp) { state, actions -> PcApp(state, actions) {} }
    private fun watch(look: Look) = workout(look, 260.dp, 260.dp) { state, actions -> WatchApp(state.today, actions, 1) }

    private fun workout(look: Look, width: Dp, height: Dp, app: @Composable (AppState, Actions) -> Unit) {
        quest.setLook(look)
        show(Tab.Workout, width, height, app)
        press("Start", "Example: Full body A")
        val sets = assertNotNull(gym.live).allSets
        press(hasContentDescription("More kg"))
        repeat(sets) { done ->
            assertEquals(done, assertNotNull(gym.live).doneSets)
            clock += 40_000
            press("Set done", "Done, start rest", "Done", *Array(5) { "Finish set ${it + 1}" })
            if (quest.restEnds() != null) press("Skip")
        }
        press("Finish workout")
        assertNull(gym.live)
        val past = gym.past.single()
        assertEquals(sets, past.sets)
        assertEquals(22.5, past.lifts.first().second.first().kg)
        assertEquals(1, gym.done)
        compose.onAllNodesWithText("1 of 3 ", substring = true).onFirst().assertExists()
    }
}
