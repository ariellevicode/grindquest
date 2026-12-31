package app.grindquest.desktop

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Tray
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import app.grindquest.core.FileJournal
import app.grindquest.core.FoodFinder
import app.grindquest.core.Look
import app.grindquest.core.Quest
import app.grindquest.ui.Actions
import app.grindquest.ui.AppState
import app.grindquest.ui.BundledFonts
import app.grindquest.ui.Extra
import app.grindquest.ui.GymPage
import app.grindquest.ui.LocalFonts
import app.grindquest.ui.LocalStill
import app.grindquest.ui.PcApp
import app.grindquest.ui.Tab
import kotlinx.coroutines.delay
import java.awt.Dimension
import java.io.File
import kotlin.system.exitProcess

private const val AUTOSTART = "autostart"

fun main(args: Array<String>) {
    val home = Home.take() ?: exitProcess(0)
    // The installed app has no console, so whatever goes wrong is written where it can be found.
    Thread.setDefaultUncaughtExceptionHandler { _, problem ->
        File(home.folder, "crash.txt").writeText(problem.stackTraceToString())
        exitProcess(1)
    }
    val quest = Quest(FileJournal(home.journal), home.device)
    // Written again at every start, because an update can move the program.
    Windows.setAutostart(quest.local(AUTOSTART, true))
    run(home, quest, startHidden = Windows.TRAY_ONLY in args)
}

private fun run(home: Home, quest: Quest, startHidden: Boolean) = application(exitProcessOnExit = true) {
    val icon = painterResource("icon.png")
    val reminding = remember { Reminding(quest) }
    val finder = remember { FoodFinder(home.folder) }
    var shown by remember { mutableStateOf(!startHidden) }
    var front by remember { mutableIntStateOf(0) }
    var tab by remember { mutableStateOf(Tab.Home) }
    var page by remember { mutableStateOf(GymPage.HOME) }
    var minute by remember { mutableIntStateOf(0) }
    val change by quest.revision.collectAsState()
    val today = remember(change, minute) { quest.today() }

    LaunchedEffect(Unit) {
        while (true) {
            minute = (System.currentTimeMillis() / 60_000).toInt()
            reminding.check()
            if (home.knocked()) { shown = true; front++ }
            delay(1000)
        }
    }

    Tray(
        icon = icon,
        tooltip = "grindquest: ${today.water.amount} of ${today.water.goal} L",
        onAction = { shown = true; front++ },
        menu = {
            Item("Open grindquest") { shown = true; front++ }
            Item("Log ${today.water.glassMl} ml") { quest.drink() }
            Menu("Look") {
                // Ticks, because a tray menu in Windows has no round option marks.
                Look.entries.forEach { look -> CheckboxItem(look.title, checked = look == today.look) { quest.setLook(look) } }
            }
            Separator()
            Item("Quit", onClick = ::exitApplication)
        },
    )

    CompositionLocalProvider(LocalFonts provides BundledFonts, LocalStill provides Windows.animationsOff) {
        reminding.open?.let { look -> ReminderWindow(look, today, reminding::drank, reminding::later) }

        val state = rememberWindowState(size = DpSize(1016.dp, 595.dp), position = WindowPosition.PlatformDefault)
        if (shown) Window(onCloseRequest = { shown = false }, state = state, title = "grindquest", icon = icon) {
            LaunchedEffect(Unit) { window.minimumSize = Dimension(640, 400) }
            LaunchedEffect(front) {
                state.isMinimized = false
                window.toFront()
            }
            LaunchedEffect(today.look) {
                val (rgb, dark) = when (today.look) {
                    Look.Trail -> 0x1c2333 to true
                    Look.Scoreboard -> 0xffffff to false
                    Look.DayLine -> 0x0a2027 to true
                }
                Windows.colourTitleBar(window.windowHandle, rgb, dark)
            }
            val actions = remember {
                Actions(
                    drink = { quest.drink() },
                    undo = quest::undoDrink,
                    toggle = quest::toggleSupplement,
                    setLook = quest::setLook,
                    setGoals = quest::setGoals,
                    addSupplement = quest::addSupplement,
                    removeSupplement = quest::removeSupplement,
                    setReminders = quest::setReminders,
                    gym = { act -> quest.act() },
                    food = { act -> quest.act() },
                    open = { page = it },
                )
            }
            PcApp(
                AppState(
                    today = today,
                    tab = tab,
                    page = page,
                    remindersOn = quest.remindersOn,
                    extras = if (!Windows.canAutostart) emptyList() else listOf(
                        Extra.Switch("Start with Windows", quest.local(AUTOSTART, true)) {
                            quest.setLocal(AUTOSTART, it)
                            Windows.setAutostart(it)
                        },
                    ),
                    stepsHint = "On your phone for now",
                    sleepHint = "On your phone for now",
                    lookNote = "The phone and the watch keep their own choice for now.",
                    version = System.getProperty("grindquest.version") ?: "",
                    finder = finder,
                ),
                actions,
                onTab = { if (it == tab) page = GymPage.HOME; tab = it },
            )
        }
    }
}
