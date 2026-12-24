package app.grindquest.desktop

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogWindow
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.rememberDialogState
import app.grindquest.core.Look
import app.grindquest.core.Quest
import app.grindquest.core.Today
import app.grindquest.ui.ReminderCard
import app.grindquest.ui.themeOf
import java.awt.GraphicsEnvironment

/** Decides when the reminder is on the screen. */
class Reminding(private val quest: Quest, private val now: () -> Long = System::currentTimeMillis) {
    /** The look the open reminder started with, or null when there is none. */
    var open by mutableStateOf<Look?>(null)
        private set
    private var since = 0L

    /** Called every second or so. Also right after the PC wakes up from sleep. */
    fun check() {
        val today = quest.today()
        val due = quest.remindersOn && today.water.next?.let { it <= today.minute } == true
        if (open != null && (!due || now() - since > STAY)) open = null
        val at = quest.nextReminder() ?: return
        if (at <= now()) {
            open = today.look
            since = now()
            quest.reminderShown()
        }
    }

    fun drank() {
        open = null
        quest.drink()
    }

    fun later() {
        open = null
        quest.snoozeWater()
    }

    companion object {
        /** An ignored reminder leaves after this long and comes back later. */
        const val STAY = 3 * 60_000L
    }
}

/** Bottom right, above everything, and never taking the keyboard from what someone is doing. */
@Composable
fun ReminderWindow(look: Look, today: Today, drank: () -> Unit, later: () -> Unit) {
    val theme = themeOf(look)
    val area = remember { GraphicsEnvironment.getLocalGraphicsEnvironment().maximumWindowBounds }
    val state = rememberDialogState(
        position = WindowPosition(
            (area.x + area.width - theme.reminderWidth - 16).dp,
            (area.y + area.height - theme.reminderHeight - 16).dp,
        ),
        size = DpSize(theme.reminderWidth.dp, theme.reminderHeight.dp),
    )
    DialogWindow(
        onCloseRequest = later,
        state = state,
        title = "grindquest reminder",
        undecorated = true,
        transparent = true,
        resizable = false,
        focusable = false,
    ) {
        remember { window.isAlwaysOnTop = true }
        ReminderCard(today.copy(look = look), drank, later)
    }
}
