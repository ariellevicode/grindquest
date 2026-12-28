package app.grindquest.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.grindquest.core.GymState
import app.grindquest.core.Look
import app.grindquest.core.Text

/** The parts a look draws settings with. The rows themselves are the same everywhere. */
internal interface Kit {
    @Composable fun Group(title: String, content: @Composable () -> Unit)
    @Composable fun Stepper(label: String, value: String, less: () -> Unit, more: () -> Unit)
    @Composable fun Switch(label: String, on: Boolean, set: (Boolean) -> Unit)
    /** [open] is for tapping the words, [press] for the button beside them. */
    @Composable fun Row(label: String, note: String, button: String?, open: (() -> Unit)?, press: () -> Unit)
    @Composable fun Input(hint: String, button: String, submit: (String) -> Unit)
    @Composable fun Field(value: String, hint: String, set: (String) -> Unit)
    @Composable fun Button(text: String, strong: Boolean, modifier: Modifier, press: () -> Unit)
    @Composable fun Week(gym: GymState)
    @Composable fun Note(text: String)
    @Composable fun Looks(state: AppState, pick: (Look) -> Unit)
}

@Composable
internal fun SettingsRows(kit: Kit, state: AppState, actions: Actions, first: Boolean = true, second: Boolean = true) {
    val goals = state.today.goals
    fun set(change: app.grindquest.core.Goals) = actions.setGoals(change)
    Column {
        if (first) {
            kit.Group("Goals") {
                if (state.today.needsSetup) kit.Note("Set your own goals here. Until you do, these are only placeholders.")
                kit.Stepper("Water a day", "${Text.litres(goals.waterMl)} L", { set(goals.copy(waterMl = goals.waterMl - 250)) }, { set(goals.copy(waterMl = goals.waterMl + 250)) })
                kit.Stepper("One glass", "${goals.glassMl} ml", { set(goals.copy(glassMl = goals.glassMl - 50)) }, { set(goals.copy(glassMl = goals.glassMl + 50)) })
                kit.Stepper("Steps a day", Text.number(goals.steps), { set(goals.copy(steps = goals.steps - 500)) }, { set(goals.copy(steps = goals.steps + 500)) })
                kit.Stepper("Time asleep", Text.hours(goals.sleepMin), { set(goals.copy(sleepMin = goals.sleepMin - 15)) }, { set(goals.copy(sleepMin = goals.sleepMin + 15)) })
                kit.Stepper("Wake up", Text.clock(goals.wakeMin), { set(goals.copy(wakeMin = goals.wakeMin - 15)) }, { set(goals.copy(wakeMin = goals.wakeMin + 15)) })
                kit.Stepper("In bed", Text.clock(goals.bedMin), { set(goals.copy(bedMin = goals.bedMin - 15)) }, { set(goals.copy(bedMin = goals.bedMin + 15)) })
                kit.Stepper("Workouts a week", "${goals.workouts}", { set(goals.copy(workouts = goals.workouts - 1)) }, { set(goals.copy(workouts = goals.workouts + 1)) })
            }
            kit.Group("Reminders") {
                kit.Switch("Water reminders", state.remindersOn, actions.setReminders)
                kit.Note("Glasses are spread from waking up until a while before bed. If you're behind, they're never squeezed together.")
            }
        }
        if (second) {
            kit.Group("Look") {
                kit.Looks(state, actions.setLook)
                state.lookNote?.let { kit.Note(it) }
            }
            if (state.extras.isNotEmpty()) kit.Group("This device") {
                state.extras.forEach { extra ->
                    when (extra) {
                        is Extra.Switch -> kit.Switch(extra.title, extra.on, extra.set)
                        is Extra.Button -> kit.Row(extra.title, extra.note, extra.label, null, extra.press)
                    }
                }
            }
            kit.Group("Supplements") {
                state.today.supplements.forEach { s -> kit.Row(s.name, "", "Remove", null) { actions.removeSupplement(s.id) } }
                kit.Input("Add another", "Add", actions.addSupplement)
            }
            kit.Group("About") {
                kit.Note("grindquest ${state.version}".trim())
                kit.Note("Fonts: Jersey 15, Sofia Sans Extra Condensed and Schibsted Grotesk, all under the SIL Open Font License 1.1.")
            }
        }
    }
}
