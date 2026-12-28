package app.grindquest.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.grindquest.core.Look
import app.grindquest.core.MemoryJournal
import app.grindquest.core.Quest
import org.junit.After
import org.junit.Rule
import org.junit.rules.Timeout
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Whole workouts by pressing what is on the screen, in every look on every device. */
class WorkoutScreenTest {
    /** A test that gets stuck says where. */
    @get:Rule(order = 0) val limit: Timeout = Timeout.seconds(60)
    @get:Rule(order = 1) val compose = createComposeRule()

    private var clock = LocalDate.of(2026, 12, 24).atTime(17, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
    private val quest = Quest(MemoryJournal(), "test", { clock }, { ZoneOffset.UTC })
    private val gym get() = quest.today().gym

    private var open by mutableStateOf(true)

    /** Otherwise the timers would run on after the test. */
    @After fun close() {
        open = false
        compose.mainClock.advanceTimeBy(100)
    }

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
        show(360.dp * 0.9f, 800.dp * 0.9f) { state, actions -> PhoneApp(state, actions, {}) }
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
        show(width, height, app)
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

    private fun show(width: Dp, height: Dp, app: @Composable (AppState, Actions) -> Unit) {
        compose.mainClock.autoAdvance = false // The timers on these screens never come to rest.
        compose.setContent { if (open) Screen(width, height, app) }
    }

    @Composable
    private fun Screen(width: Dp, height: Dp, app: @Composable (AppState, Actions) -> Unit) {
        val change by quest.revision.collectAsState()
        var page by remember { mutableStateOf("") }
        val actions = remember { Actions(gym = { it(quest) }, open = { page = it }) }
        CompositionLocalProvider(LocalFonts provides BundledFonts, LocalStill provides true, LocalClock provides { clock }) {
            Box(Modifier.size(width, height)) { app(AppState(remember(change) { quest.today() }, Tab.Workout, page = page, version = "1"), actions) }
        }
    }

    /** Presses the first button that says one of these. */
    private fun press(vararg names: String) = press(names.map { hasText(it, substring = it.startsWith("Example")) }.reduce(SemanticsMatcher::or))
    /** Presses the button at the same height as this text. */
    private fun pressBeside(row: String, name: String) {
        val text = compose.onAllNodesWithText(row).onFirst().fetchSemanticsNode()
        val middle = text.positionInRoot.y + text.size.height / 2
        press(hasText(name) and SemanticsMatcher("in the row of $row") { it.positionInRoot.y < middle && middle < it.positionInRoot.y + it.size.height })
    }

    private fun press(what: SemanticsMatcher) {
        val found = compose.onAllNodes(what and hasClickAction()).onFirst().fetchSemanticsNode()
        val button = compose.onNode(SemanticsMatcher("the same button") { it.id == found.id })
        compose.runOnUiThread { bringIntoView(found) }
        settle()
        button.performClick()
        settle()
    }

    /** performScrollTo waits for the scrolling to end, which it never does while this test holds the clock. */
    private fun bringIntoView(node: SemanticsNode) {
        val list = generateSequence(node.parent) { it.parent }.firstOrNull { SemanticsActions.ScrollBy in it.config } ?: return
        val above = node.positionInRoot.y - list.positionInRoot.y
        val below = above + node.size.height - list.size.height
        val by = if (above < 0) above else if (below > 0) below else return
        list.config[SemanticsActions.ScrollBy].action?.invoke(0f, by)
    }

    private fun settle() = repeat(2) {
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(500)
    }
}
