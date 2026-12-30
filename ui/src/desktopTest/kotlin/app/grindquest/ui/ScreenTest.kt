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
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.Dp
import app.grindquest.core.FoodFinder
import app.grindquest.core.MemoryJournal
import app.grindquest.core.Quest
import org.junit.After
import org.junit.Rule
import org.junit.rules.Timeout
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset

/** Uses the app the way a person does: by pressing what is on the screen. */
abstract class ScreenTest(start: LocalTime) {
    /** A test that gets stuck says where. */
    @get:Rule(order = 0) val limit: Timeout = Timeout.seconds(60)
    @get:Rule(order = 1) val compose = createComposeRule()

    protected var clock = LocalDate.of(2026, 12, 24).atTime(start).toInstant(ZoneOffset.UTC).toEpochMilli()
    protected val quest = Quest(MemoryJournal(), "test", { clock }, { ZoneOffset.UTC })
    protected var finder: FoodFinder? = null
    protected var scan: (() -> Unit)? = null
    protected var page by mutableStateOf("")

    private var open by mutableStateOf(true)

    /** Otherwise the timers would run on after the test. */
    @After fun close() {
        open = false
        compose.mainClock.advanceTimeBy(100)
    }

    protected fun show(tab: Tab, width: Dp, height: Dp, app: @Composable (AppState, Actions) -> Unit) {
        compose.mainClock.autoAdvance = false // The timers on these screens never come to rest.
        compose.setContent { if (open) Screen(tab, width, height, app) }
    }

    @Composable
    private fun Screen(tab: Tab, width: Dp, height: Dp, app: @Composable (AppState, Actions) -> Unit) {
        val change by quest.revision.collectAsState()
        val actions = remember { Actions(gym = { it(quest) }, food = { it(quest) }, scan = scan, open = { page = it }) }
        CompositionLocalProvider(LocalFonts provides BundledFonts, LocalStill provides true, LocalClock provides { clock }) {
            Box(Modifier.size(width, height)) { app(AppState(remember(change) { quest.today() }, tab, page = page, version = "1", finder = finder), actions) }
        }
    }

    protected fun type(field: String, text: String) {
        val found = compose.onNode(hasSetTextAction() and hasContentDescription(field))
        compose.runOnUiThread { bringIntoView(found.fetchSemanticsNode()) }
        settle()
        found.performTextReplacement(text)
        settle()
    }

    /** Taps a number and types, the way a finger and a keyboard do. */
    protected fun tapAndType(field: String, text: String) {
        press(hasSetTextAction() and hasContentDescription(field))
        compose.onNode(hasSetTextAction() and hasContentDescription(field)).performTextInput(text)
        settle()
    }

    /** Whether this stands somewhere on the page. */
    protected fun says(text: String) = compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()

    /** Presses the first button that says one of these. */
    protected fun press(vararg names: String) = press(names.map { hasText(it, substring = it.startsWith("Example")) }.reduce(SemanticsMatcher::or))
    /** Presses the button at the same height as this text. */
    protected fun pressBeside(row: String, name: String) {
        val text = compose.onAllNodesWithText(row).onFirst().fetchSemanticsNode()
        val middle = text.positionInRoot.y + text.size.height / 2
        press(hasText(name) and SemanticsMatcher("in the row of $row") { it.positionInRoot.y < middle && middle < it.positionInRoot.y + it.size.height })
    }

    protected fun press(what: SemanticsMatcher) {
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

    protected fun settle() = repeat(2) {
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(500)
    }
}
