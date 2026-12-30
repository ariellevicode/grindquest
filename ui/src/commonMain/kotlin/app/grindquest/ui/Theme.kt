package app.grindquest.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import app.grindquest.core.Look
import app.grindquest.core.Today

/**
 * A look is a full set of screens over the same state, not a set of colours. It never calculates:
 * what it shows comes ready-made in [AppState] and [Today].
 */
interface Theme {
    val ground: Color
    val accent: Color
    /** True when the clock and the battery stand on something dark. */
    fun darkTop(tab: Tab, page: String): Boolean
    /** The same for the bar at the bottom. */
    val darkBottom: Boolean

    @Composable fun Phone(state: AppState, actions: Actions, onTab: (Tab) -> Unit, bars: Bars)

    /** The PC window, drawn for 1000 x 556 and wider. */
    @Composable fun Pc(state: AppState, actions: Actions, onTab: (Tab) -> Unit)

    /** The watch, on a square of 260 units that the caller scales to the screen. */
    @Composable fun Watch(today: Today, actions: Actions)

    @Composable fun WatchGym(today: Today, actions: Actions)

    @Composable fun WatchFood(today: Today, actions: Actions)

    @Composable fun WatchMore(today: Today, actions: Actions)

    /** What stands under the camera while a barcode is looked for. */
    @Composable fun Scan(sheet: ScanSheet)

    /** The PC reminder, [reminderWidth] x [reminderHeight]. */
    @Composable fun Reminder(today: Today, drank: () -> Unit, later: () -> Unit)
    val reminderWidth: Int
    val reminderHeight: Int
}

fun themeOf(look: Look): Theme = when (look) {
    Look.Trail -> TrailTheme
    Look.Scoreboard -> ScoreboardTheme
    Look.DayLine -> DayLineTheme
}
