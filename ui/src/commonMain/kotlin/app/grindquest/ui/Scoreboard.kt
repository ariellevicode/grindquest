package app.grindquest.ui

import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.grindquest.core.Look
import app.grindquest.core.SleepState
import app.grindquest.core.SupplementState
import app.grindquest.core.Text
import app.grindquest.core.Today

/** White and vermilion. Every goal is a strip that fills as the day goes and turns black when done. */
internal object ScoreboardTheme : Theme {
    private val Ink = Color(0xFF111111)
    private val White = Color.White
    private val Hot = Color(0xFFFF5A36)
    private val Muted = Color(0xFF5C5C5C)
    private val Track = Color(0xFFECECEC)
    private val Outline = Color(0xFF767676)

    override val ground = White
    override val accent = Hot
    override val darkBars = false
    override val reminderWidth = 380
    override val reminderHeight = 180

    private val Family = staticCompositionLocalOf<FontFamily> { error("Scoreboard font not loaded") }
    private val rule = 2.dp

    @Composable
    private fun Fonts(content: @Composable () -> Unit) {
        val font = family("sofia-600" to FontWeight.SemiBold, "sofia-800" to FontWeight.ExtraBold)
        CompositionLocalProvider(Family provides font, content = content)
    }

    @Composable
    private fun big(size: Number, color: Color = Ink, tight: Double = 0.0) = type(Family.current, size, 800, color, tight)

    @Composable
    private fun small(size: Number = 19, color: Color = Ink) = type(Family.current, size, 600, color)

    @Composable
    private fun Block(text: String, modifier: Modifier, size: Number = 22, fill: Color = Ink, color: Color = White, onClick: () -> Unit) {
        val (source, pressed) = rememberPress()
        Box(
            modifier.background(if (pressed) Muted else fill).pressable(source, onClick),
            contentAlignment = Alignment.Center,
        ) { BasicText(text, style = big(size, color).copy(textAlign = TextAlign.Center), maxLines = 1, softWrap = false) }
    }

    /** Fills from the left, or from the bottom when [upright]; black wipes across once [done]. */
    @Composable
    private fun Strip(
        modifier: Modifier, fraction: Float, done: Boolean, upright: Boolean = false,
        content: @Composable BoxScope.(ink: Color) -> Unit,
    ) {
        val fill = moving(fraction, tween(220, easing = EaseOut))
        val wipe = moving(if (done) 1f else 0f, tween(300))
        Box(
            modifier.background(White).drawBehind {
                fun part(color: Color, share: Float) {
                    if (upright) drawRect(color, Offset(0f, size.height * (1 - share)), Size(size.width, size.height * share))
                    else drawRect(color, size = Size(size.width * share, size.height))
                }
                part(Hot, fill)
                if (wipe > 0f) part(Ink, wipe)
                val line = lerp(Ink, Color(0xFF444444), wipe)
                if (upright) drawRect(line, Offset(size.width - rule.toPx(), 0f), Size(rule.toPx(), size.height))
                else drawRect(line, Offset(0f, size.height - rule.toPx()), Size(size.width, rule.toPx()))
            },
        ) { content(if (wipe > 0.5f) White else Ink) }
    }

    @Composable
    private fun Undo(modifier: Modifier, ink: Color, size: Number, onClick: () -> Unit) =
        Box(modifier.press("Undo the last drink", onClick = onClick), contentAlignment = Alignment.CenterStart) {
            BasicText("Undo", style = small(size, ink).copy(textDecoration = TextDecoration.Underline))
        }

    // Phone

    @Composable
    override fun Phone(state: AppState, actions: Actions, onTab: (Tab) -> Unit, bars: Bars) = Fonts {
        val today = state.today
        Column(Modifier.fillMaxSize().background(White).padding(top = bars.top)) {
            Box(Modifier.fillMaxWidth().height(56.dp)) {
                val title = when (state.tab) {
                    Tab.Home -> today.weekday
                    Tab.Sleep -> "Sleep"
                    Tab.Settings -> if (today.needsSetup) "Set your goals" else "Settings"
                }
                Put(title, 16.dp, 40.dp, big(30))
                Put(today.dateText, 16.dp, 40.dp, small(22, Muted), Side.End)
                Box(Modifier.fillMaxWidth().height(rule).align(Alignment.BottomCenter).background(Ink))
            }
            Box(Modifier.weight(1f)) {
                when (state.tab) {
                    Tab.Home -> Home(state, actions)
                    Tab.Sleep -> Tall { SleepView(state) }
                    Tab.Settings -> Page(16.dp) { SettingsRows(Parts, state, actions) }
                }
            }
            Row(Modifier.fillMaxWidth().background(White).drawBehind { drawRect(Ink, size = Size(size.width, rule.toPx())) }) {
                Tab.entries.forEach { tab ->
                    val on = tab == state.tab
                    Box(
                        Modifier.weight(1f).background(if (on) Ink else Color.Transparent).tab(on) { onTab(tab) }.padding(bottom = bars.bottom).height(60.dp),
                        contentAlignment = Alignment.Center,
                    ) { BasicText(tabName(tab), style = big(20, if (on) White else Ink)) }
                }
            }
        }
    }

    private fun tabName(tab: Tab) = when (tab) {
        Tab.Home -> Look.Scoreboard.home
        Tab.Sleep -> "Sleep"
        Tab.Settings -> "Settings"
    }

    @Composable
    private fun Home(state: AppState, actions: Actions) = Tall { room ->
        val today = state.today
        val extra = (56 * today.supplements.size).dp
        val free = maxOf(room - extra, 470.dp)
        val tall = free * 0.46f
        val rest = (free - tall) / 2
        val water = today.water
        Strip(Modifier.fillMaxWidth().height(tall), water.fraction, water.done) { ink ->
            Put(water.amount, 10.dp, tall - 58.dp, big(minOf(tall.value * 0.88f, 230f), ink, -4.0), room = 216.dp)
            Put("of ${water.goal} litres", 236.dp, 46.dp, big(26, ink), room = 112.dp)
            Put("${water.glasses} of ${water.glassesGoal} glasses", 236.dp, 72.dp, small(19, ink), room = 112.dp)
            Put("Water", 16.dp, tall - 17.dp, big(24, ink))
            Put(water.note, 84.dp, tall - 17.dp, small(19, ink))
            if (water.canUndo) Undo(Modifier.offset(236.dp, 84.dp).size(96.dp, 48.dp), ink, 19, actions.undo)
            Block(
                water.add, Modifier.align(Alignment.BottomEnd).padding(end = 16.dp, bottom = 16.dp).size(108.dp, 64.dp),
                27, if (water.done) White else Ink, if (water.done) Ink else White, actions.drink,
            )
        }
        val number = minOf(rest.value * 0.72f, 104f)
        val at = rest - 47.dp
        Strip(Modifier.fillMaxWidth().height(rest), today.steps.fraction, today.steps.done) { ink ->
            Put(today.steps.total?.let(Text::number) ?: "–", 14.dp, at, big(number, ink))
            Put("Steps", 16.dp, rest - 14.dp, big(22, ink))
            Put(if (today.steps.total == null) state.stepsHint else today.steps.note, 16.dp, rest - 14.dp, small(19, ink), Side.End, 260.dp)
        }
        val night = today.sleep.night
        Strip(Modifier.fillMaxWidth().height(rest), today.sleep.fraction, today.sleep.done) { ink ->
            Put(night?.let { Text.hours(it.asleepMin) } ?: "–", 14.dp, at, big(number, ink), room = 166.dp)
            if (night?.deepMin != null) {
                Put("Deep  ${Text.hours(night.deepMin!!)}", 200.dp, at - 26.dp, big(20, ink))
                Put("REM  ${Text.hours(night.remMin ?: 0)}", 200.dp, at - 2.dp, big(20, ink))
            }
            Put("Asleep", 16.dp, rest - 14.dp, big(22, ink))
            Put(if (night == null) state.sleepHint else today.sleep.note, 16.dp, rest - 14.dp, small(19, ink), Side.End, 260.dp)
        }
        today.supplements.forEach { Dose(it, Modifier.fillMaxWidth().height(56.dp), actions.toggle) }
    }

    @Composable
    private fun Dose(dose: SupplementState, modifier: Modifier, toggle: (String) -> Unit) {
        val ink = if (dose.taken) White else Ink
        Box(
            modifier.background(if (dose.taken) Ink else White)
                .check(dose.taken, dose.name) { toggle(dose.id) }
                .drawBehind { drawRect(Ink, Offset(0f, size.height - rule.toPx()), Size(size.width, rule.toPx())) },
        ) {
            Put(dose.name, 16.dp, 36.dp, big(26, ink), room = 176.dp)
            Put(dose.note, 52.dp, 35.dp, small(19, ink), Side.End)
            if (dose.taken) Box(Modifier.align(Alignment.CenterEnd).padding(end = 18.dp).size(20.dp).drawBehind { with(Tick) { draw(0f, 0f, size.width, White, 3f, StrokeCap.Butt) } })
            else Box(Modifier.align(Alignment.CenterEnd).padding(end = 15.dp).size(26.dp).border(2.5.dp, Outline))
        }
    }

    @Composable
    private fun SleepView(state: AppState, wide: Boolean = false) {
        val sleep = state.today.sleep
        val night = sleep.night
        if (!wide) Strip(Modifier.fillMaxWidth().height(200.dp), sleep.fraction, sleep.done) { ink ->
            Put(night?.let { Text.hours(it.asleepMin) } ?: "–", 10.dp, 144.dp, big(170, ink, -3.0), room = 330.dp)
            Put("Asleep", 16.dp, 184.dp, big(24, ink))
            Put(if (night == null) state.sleepHint else sleep.note, 16.dp, 184.dp, small(19, ink), Side.End, 250.dp)
        }
        if (night?.deepMin != null) {
            val all = (night.asleepMin + (night.awakeMin ?: 0)).coerceAtLeast(1)
            listOf("Deep" to night.deepMin, "REM" to night.remMin, "Light" to night.lightMin, "Awake" to night.awakeMin).forEach { (name, min) ->
                Strip(Modifier.fillMaxWidth().height(50.dp), (min ?: 0) / all.toFloat(), false) { ink ->
                    Put(name, 16.dp, 33.dp, big(24, ink))
                    Put(Text.hours(min ?: 0), 72.dp, 34.dp, big(28, ink), Side.End)
                    Put("${(min ?: 0) * 100 / all}%", 16.dp, 33.dp, small(19, ink), Side.End)
                }
            }
        }
        Column(Modifier.padding(16.dp)) {
            BasicText("Last 7 nights", style = big(24))
            BasicText(sleep.average?.let { "average ${Text.hours(it)}" } ?: "fills up as nights come in", Modifier.padding(bottom = 12.dp), small(19, Muted))
            NightBars(sleep, if (wide) 104.dp else 96.dp, Ink, Hot, Outline, small(18))
            BasicText(sleep.tip, Modifier.padding(top = 14.dp), big(20))
        }
    }

    // PC

    @Composable
    override fun Pc(state: AppState, actions: Actions, onTab: (Tab) -> Unit) = Fonts {
        val today = state.today
        Column(Modifier.fillMaxSize().background(White)) {
            Box(Modifier.fillMaxWidth().height(64.dp)) {
                Put("${today.weekday} ${today.dateText}", 20.dp, 42.dp, big(30))
                Row(Modifier.align(Alignment.TopEnd)) {
                    Tab.entries.forEach { tab ->
                        val on = tab == state.tab
                        Box(Modifier.size(100.dp, 62.dp).background(if (on) Ink else White).tab(on) { onTab(tab) }, contentAlignment = Alignment.Center) {
                            BasicText(tabName(tab), style = big(21, if (on) White else Ink))
                        }
                    }
                }
                Box(Modifier.fillMaxWidth().height(rule).align(Alignment.BottomCenter).background(Ink))
            }
            when (state.tab) {
                Tab.Home -> PcHome(state, actions)
                Tab.Sleep -> Row(Modifier.fillMaxSize()) {
                    PcSleep(state, Modifier.width(360.dp).fillMaxHeight(), full = false)
                    Box(Modifier.weight(1f)) { Tall { SleepView(state, wide = true) } }
                }
                Tab.Settings -> Row(Modifier.fillMaxSize()) {
                    Box(Modifier.weight(0.82f)) { Page(20.dp) { SettingsRows(Parts, state, actions, second = false) } }
                    Box(Modifier.width(rule).fillMaxHeight().background(Ink))
                    Box(Modifier.weight(1f)) { Page(20.dp) { SettingsRows(Parts, state, actions, first = false) } }
                }
            }
        }
    }

    @Composable
    private fun PcHome(state: AppState, actions: Actions) {
        val today = state.today
        val water = today.water
        Row(Modifier.fillMaxWidth().fillMaxHeight((556 - 64 - 98) / (556 - 64).toFloat())) {
            Strip(Modifier.weight(1.15f).fillMaxHeight(), water.fraction, water.done, upright = true) { ink ->
                Put("Water", 14.dp, 32.dp, big(26, ink))
                Put("of ${water.goal} litres", 16.dp, 32.dp, small(21, ink), Side.End)
                Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(392.dp)) {
                    Put(water.amount, 10.dp, 250.dp, big(230, ink, -4.0), room = 330.dp)
                    Put("${water.glasses} of ${water.glassesGoal} glasses, ${water.note}", 16.dp, 290.dp, small(20, ink), room = 260.dp)
                    if (water.canUndo) Undo(Modifier.align(Alignment.TopEnd).offset(y = 260.dp).size(64.dp, 48.dp), ink, 20, actions.undo)
                    Block(
                        water.add, Modifier.fillMaxWidth().padding(start = 16.dp, end = 18.dp).offset(y = 318.dp).height(58.dp),
                        28, if (water.done) White else Ink, if (water.done) Ink else White, actions.drink,
                    )
                }
            }
            Strip(Modifier.weight(1f).fillMaxHeight(), today.steps.fraction, today.steps.done, upright = true) { ink ->
                Put("Steps", 14.dp, 32.dp, big(26, ink))
                Put("of ${Text.number(today.steps.goal)}", 16.dp, 32.dp, small(21, ink), Side.End)
                Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(392.dp)) {
                    Put(today.steps.total?.let(Text::number) ?: "–", 12.dp, 250.dp, big(140, ink, -1.0), room = 280.dp)
                    Put(if (today.steps.total == null) state.stepsHint else today.steps.note, 16.dp, 290.dp, small(20, ink), room = 280.dp)
                }
            }
            PcSleep(state, Modifier.weight(1f).fillMaxHeight(), full = true)
        }
        Row(Modifier.fillMaxSize().drawBehind { drawRect(Ink, size = Size(size.width, rule.toPx())) }.padding(top = rule)) {
            today.supplements.take(3).forEach { dose ->
                val ink = if (dose.taken) White else Ink
                Box(
                    Modifier.width(300.dp).fillMaxHeight().background(if (dose.taken) Ink else White).check(dose.taken, dose.name) { actions.toggle(dose.id) }
                        .drawBehind { drawRect(Ink, Offset(size.width - rule.toPx(), 0f), Size(rule.toPx(), size.height)) },
                ) {
                    Put(dose.name, 16.dp, 42.dp, big(30, ink), room = 214.dp)
                    Put(dose.note, 16.dp, 72.dp, small(20, ink))
                    if (dose.taken) Box(Modifier.align(Alignment.CenterEnd).padding(end = 24.dp).size(28.dp).drawBehind { with(Tick) { draw(0f, 0f, size.width, White, 4f, StrokeCap.Butt) } })
                    else Box(Modifier.align(Alignment.CenterEnd).padding(end = 24.dp).size(30.dp).border(2.5.dp, Outline))
                }
            }
            if (today.supplements.size < 3) Box(Modifier.weight(1f).fillMaxHeight()) {
                Put("${today.percent}% of today done", 20.dp, 42.dp, big(30))
                Put(today.sleep.tip, 20.dp, 72.dp, small(20, Muted), room = 360.dp)
            }
        }
    }

    @Composable
    private fun PcSleep(state: AppState, modifier: Modifier, full: Boolean) {
        val sleep = state.today.sleep
        val night = sleep.night
        Strip(modifier, sleep.fraction, sleep.done, upright = true) { ink ->
            Put("Asleep", 14.dp, 32.dp, big(26, ink))
            Put("of ${Text.hours(sleep.goalMin)}", 16.dp, 32.dp, small(21, ink), Side.End)
            Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(392.dp)) {
                Put(night?.let { Text.hours(it.asleepMin) } ?: "–", 12.dp, 250.dp, big(if (full) 150 else 190, ink, -1.0), room = if (full) 280.dp else 330.dp)
                Put(if (night == null) state.sleepHint else sleep.note, 16.dp, 290.dp, small(20, ink), room = 280.dp)
                if (full && night?.deepMin != null) {
                    Put("Deep ${Text.hours(night.deepMin!!)}", 16.dp, 336.dp, big(22, ink))
                    Put("REM ${Text.hours(night.remMin ?: 0)}", 16.dp, 364.dp, big(22, ink))
                }
            }
        }
    }

    // Watch

    /** The same words twice: white above the fill, black where the fill covers them. */
    @Composable
    override fun Watch(today: Today, actions: Actions) = Fonts {
        val water = today.water
        val fill = moving(water.fraction, tween(220, easing = EaseOut))
        Box(
            Modifier.size(260.dp).background(Color.Black)
                .drawBehind { drawRect(Hot, Offset(0f, size.height * (1 - fill)), Size(size.width, size.height * fill)) }
                .press(onClick = actions.drink)
                .semantics { contentDescription = "Water, ${water.amount} of ${water.goal} litres. Log ${water.glassMl} millilitres" },
        ) {
            WatchWords(today, White, Modifier.drawWithContent { clipRect(bottom = size.height * (1 - fill)) { this@drawWithContent.drawContent() } })
            WatchWords(today, Ink, Modifier.drawWithContent { clipRect(top = size.height * (1 - fill)) { this@drawWithContent.drawContent() } })
        }
    }

    @Composable
    private fun WatchWords(today: Today, color: Color, modifier: Modifier) =
        Box(modifier.size(260.dp).clearAndSetSemantics { }) {
            Put(today.water.next?.let(Text::clock) ?: "done", 130.dp, 46.dp, big(24, color), Side.Mid)
            Put(today.water.amount, 130.dp, 166.dp, big(132, color, -3.0), Side.Mid, 210.dp)
            Put(today.water.add, 130.dp, 207.dp, big(34, color), Side.Mid)
            Put("of ${today.water.goal} litres", 130.dp, 234.dp, small(21, color), Side.Mid)
        }

    @Composable
    override fun WatchMore(today: Today, actions: Actions) = Fonts {
        Box(Modifier.size(260.dp).background(Color.Black)) {
            WatchPage({
                Put(today.steps.total?.let(Text::number) ?: "–", 122.dp + 16.dp, 86.dp, big(50, White), Side.End, 92.dp)
                Put("steps", 138.dp, 112.dp, small(22, White), Side.End)
                Box(Modifier.offset(129.dp, 46.dp).size(2.dp, 68.dp).background(Hot))
                Put(today.sleep.night?.let { Text.hours(it.asleepMin) } ?: "–", 140.dp, 86.dp, big(50, White), room = 92.dp)
                Put("asleep", 140.dp, 112.dp, small(22, White))
            }) {
                today.supplements.forEach { dose ->
                    Box(
                        Modifier.fillMaxWidth().padding(bottom = 4.dp).height(64.dp).background(if (dose.taken) Hot else White)
                            .check(dose.taken, dose.name) { actions.toggle(dose.id) },
                    ) {
                        Put(dose.name, 130.dp, 30.dp, big(28), Side.Mid, 200.dp)
                        Put(if (dose.taken) dose.note else "tap when taken", 130.dp, 53.dp, small(21), Side.Mid)
                    }
                }
            }
        }
    }

    // PC reminder

    @Composable
    override fun Reminder(today: Today, drank: () -> Unit, later: () -> Unit) = Fonts {
        val water = today.water
        Box(Modifier.size(380.dp, 180.dp).background(Hot).border(3.dp, Ink)) {
            Put("${water.glassMl} ml", 16.dp, 108.dp, big(118, Ink, -2.0), room = 240.dp)
            Put("Water", 16.dp, 40.dp, big(26), Side.End)
            Put("${water.amount} of ${water.goal} L", 16.dp, 66.dp, small(20), Side.End)
            Block("Drank it", Modifier.offset(16.dp, 122.dp).size(226.dp, 44.dp), 24, onClick = drank)
            Block("In 15 min", Modifier.offset(250.dp, 122.dp).size(114.dp, 44.dp), 21, White, Ink, later)
        }
    }

    // Settings

    private object Parts : Kit {
        private fun Modifier.line() = drawBehind { drawRect(Color(0xFFD0D0D0), Offset(0f, size.height - 1.5.dp.toPx()), Size(size.width, 1.5.dp.toPx())) }

        @Composable
        override fun Group(title: String, content: @Composable () -> Unit) {
            BasicText(title, Modifier.fillMaxWidth().padding(top = 20.dp).drawBehind { drawRect(Ink, Offset(0f, size.height - rule.toPx()), Size(size.width, rule.toPx())) }.padding(bottom = 8.dp), big(30))
            content()
        }

        @Composable
        override fun Stepper(label: String, value: String, less: () -> Unit, more: () -> Unit) =
            Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).line(), verticalAlignment = Alignment.CenterVertically) {
                BasicText(label, Modifier.weight(1f), big(22))
                Block("−", Modifier.size(48.dp).semantics { contentDescription = "Less: $label" }, 28, onClick = less)
                BasicText(value, Modifier.width(92.dp), big(28).copy(textAlign = TextAlign.Center), maxLines = 1)
                Block("+", Modifier.size(48.dp).semantics { contentDescription = "More: $label" }, 28, onClick = more)
            }

        @Composable
        override fun Switch(label: String, on: Boolean, set: (Boolean) -> Unit) =
            Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).line().check(on, label, set), verticalAlignment = Alignment.CenterVertically) {
                BasicText(label, Modifier.weight(1f), big(22))
                Box(Modifier.size(64.dp, 40.dp).background(if (on) Ink else White).border(2.dp, Ink), contentAlignment = Alignment.Center) {
                    BasicText(if (on) "On" else "Off", style = big(22, if (on) White else Ink))
                }
            }

        @Composable
        override fun Row(label: String, note: String, button: String?, press: () -> Unit) =
            Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).line().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(end = 8.dp)) {
                    BasicText(label, style = big(22))
                    if (note.isNotEmpty()) BasicText(note, style = small(19, Muted))
                }
                if (button != null) Block(button, Modifier.height(48.dp).widthIn(min = 96.dp), 22, onClick = press)
            }

        @Composable
        override fun Input(hint: String, button: String, submit: (String) -> Unit) =
            TextInput(hint, big(22), Muted, Modifier.border(2.dp, Ink), submit) { Block(button, Modifier.size(96.dp, 48.dp), 22, onClick = it) }

        @Composable
        override fun Note(text: String) = BasicText(text, Modifier.padding(top = 10.dp), small(19, Muted))

        @Composable
        override fun Looks(state: AppState, pick: (Look) -> Unit) =
            LookList(state, pick, big(28), small(19, Muted)) { on, content ->
                Box(Modifier.border(if (on) 4.dp else 2.dp, Ink).padding(if (on) 4.dp else 2.dp)) { content() }
            }
    }
}
