package app.grindquest.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import app.grindquest.core.Quest
import app.grindquest.core.Today
import app.grindquest.ui.Actions
import kotlinx.coroutines.delay

/** Today as the screen should show it: fresh after every change, every new minute and every [visit]. */
@Composable
fun Quest.live(visit: Int = 0): Today {
    val change by revision.collectAsState()
    var minute by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000 - System.currentTimeMillis() % 60_000 + 50)
            minute++
        }
    }
    return remember(change, minute, visit) { today() }
}

fun Quest.actions(feel: () -> Unit = {}, scan: (() -> Unit)? = null, open: (String) -> Unit = {}) = Actions(
    drink = { drink(); feel() },
    undo = ::undoDrink,
    toggle = { toggleSupplement(it); feel() },
    setLook = ::setLook,
    setGoals = ::setGoals,
    addSupplement = ::addSupplement,
    removeSupplement = ::removeSupplement,
    setReminders = ::setReminders,
    gym = { act ->
        val before = setsDone()
        act()
        if (setsDone() != before) feel()
    },
    food = { act ->
        val before = foods()
        act()
        if (foods() > before) feel()
    },
    scan = scan,
    open = open,
)

private fun Quest.foods() = today().food.days.sumOf { it.eaten.size }
private fun Quest.setsDone() = today().gym.live?.doneSets ?: 0
