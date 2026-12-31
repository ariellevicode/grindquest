package app.grindquest.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import app.grindquest.core.Look
import app.grindquest.core.Today

/** The phone app. Screens are drawn 360 dp wide and shrink as a whole on anything narrower. */
@Composable
fun PhoneApp(state: AppState, actions: Actions, onTab: (Tab) -> Unit, bars: Bars = Bars()) {
    val theme = themeOf(state.today.look)
    BoxWithConstraints(Modifier.fillMaxSize().background(theme.ground)) {
        val factor = (maxWidth / 360.dp).coerceAtMost(1f)
        Scaled(factor) { theme.Phone(state, actions, onTab, Bars(bars.top / factor, bars.bottom / factor, bars.typing)) }
    }
}

/** The PC window's content. Drawn for 1000 x 556, scaled to the window without stretching. */
@Composable
fun PcApp(state: AppState, actions: Actions, onTab: (Tab) -> Unit) {
    val theme = themeOf(state.today.look)
    BoxWithConstraints(Modifier.fillMaxSize().background(theme.ground).clipToBounds()) {
        Scaled(minOf(maxWidth / 1000.dp, maxHeight / 556.dp).coerceIn(0.5f, 3f)) { theme.Pc(state, actions, onTab) }
    }
}

/** The watch app: water first, then the workout, food and everything else, one swipe apart. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun WatchApp(today: Today, actions: Actions, startPage: Int = if (today.gym.live != null) 1 else 0) {
    val theme = themeOf(today.look)
    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black)) {
        Scaled(minOf(maxWidth, maxHeight) / 260.dp) {
            val pages = rememberPagerState(startPage) { 4 }
            val live = today.gym.live?.id
            LaunchedEffect(live) { if (live != null) pages.scrollToPage(1) }
            VerticalPager(pages, Modifier.size(260.dp).align(Alignment.Center)) { page ->
                when (page) {
                    0 -> theme.Watch(today, actions)
                    1 -> theme.WatchGym(today, actions)
                    2 -> theme.WatchFood(today, actions)
                    else -> theme.WatchMore(today, actions)
                }
            }
        }
    }
}

@Composable
fun ReminderCard(today: Today, drank: () -> Unit, later: () -> Unit) {
    themeOf(today.look).Reminder(today, drank, later)
}

/** The real home screen of a look, small, for the picker. */
@Composable
internal fun LookPreview(look: Look, state: AppState, modifier: Modifier) {
    val shown = state.copy(today = state.today.copy(look = look), tab = Tab.Home)
    BoxWithConstraints(modifier.clipToBounds().clearAndSetSemantics { }, contentAlignment = Alignment.TopStart) {
        val factor = maxWidth / 360.dp
        Scaled(factor) {
            Box(Modifier.requiredSize(360.dp, maxHeight / factor).align(Alignment.Center)) {
                themeOf(look).Phone(shown, Actions(), {}, Bars(top = 24.dp))
            }
        }
    }
}
