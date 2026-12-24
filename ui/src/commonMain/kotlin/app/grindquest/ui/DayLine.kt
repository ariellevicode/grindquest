package app.grindquest.ui

import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.grindquest.core.DAY
import app.grindquest.core.Event
import app.grindquest.core.EventKind
import app.grindquest.core.Look
import app.grindquest.core.SleepState
import app.grindquest.core.Stage
import app.grindquest.core.SupplementState
import app.grindquest.core.Text
import app.grindquest.core.Today
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Dark petrol. The day is one line with now on it: done above, coming below. */
internal object DayLineTheme : Theme {
    private val Ground = Color(0xFF0F2D35)
    private val Morning = Color(0xFF17404A)
    private val Night = Color(0xFF0A2027)
    private val Bar = Color(0xFF071A20)
    private val Now = Color(0xFFF3F7F4)
    private val Light = Color(0xFFEEF6F3)
    private val Dim = Color(0xFFA3C0C2)
    private val Dark = Color(0xFF0B242B)
    private val DarkDim = Color(0xFF4B666B)
    private val Apricot = Color(0xFFFFB27A)
    private val Track = Color(0xFFCFDCD9)
    private val Ahead = Color(0xFF3B6670)
    private val Chip = Color(0xFF1F4D58)
    private val Step = Color(0xFFDFE9E6)
    private val Rest = Color(0xFF86A5A9)

    override val ground = Ground
    override val accent = Apricot
    override val darkBars = true
    override val reminderWidth = 368
    override val reminderHeight = 168

    private val Family = staticCompositionLocalOf<FontFamily> { error("Day line font not loaded") }

    @Composable
    private fun Fonts(content: @Composable () -> Unit) {
        val font = family("schibsted-400" to FontWeight.Normal, "schibsted-600" to FontWeight.SemiBold, "schibsted-700" to FontWeight.Bold)
        CompositionLocalProvider(Family provides font, content = content)
    }

    @Composable
    private fun t(size: Number, weight: Int, color: Color, tight: Double = 0.0) = type(Family.current, size, weight, color, tight)

    /** The one line everything hangs on. */
    private val lineX = 74.dp

    private fun DrawScope.line(color: Color, from: Float = 0f, to: Float = size.height) =
        drawRect(color, Offset(lineX.toPx() - 1.5.dp.toPx(), from), Size(3.dp.toPx(), to - from))

    private fun DrawScope.drop(x: Float, y: Float, r: Float, color: Color, outline: Float? = null) = with(Drop) { draw(x, y, r, color, outline) }

    @Composable
    private fun Pill(text: String, modifier: Modifier, fill: Color, ink: Color, size: Number = 17, weight: Int = 700, drop: Boolean = false, onClick: () -> Unit) {
        val (source, pressed) = rememberPress()
        Row(
            modifier.background(if (pressed) fill.copy(alpha = 0.75f) else fill, CircleShape).pressable(source, onClick),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (drop) Box(Modifier.padding(end = 7.dp).size(14.dp, 19.dp).drawBehind { drop(this.size.width / 2, this.size.height * 0.54f, 9.dp.toPx(), ink) })
            BasicText(text, style = t(size, weight, ink), maxLines = 1, softWrap = false)
        }
    }

    @Composable
    private fun Undo(modifier: Modifier, ink: Color, onClick: () -> Unit) =
        Box(modifier.press("Undo the last drink", onClick = onClick), contentAlignment = Alignment.Center) {
            BasicText("Undo", style = t(14, 600, ink).copy(textDecoration = TextDecoration.Underline))
        }

    private fun tabName(tab: Tab) = when (tab) {
        Tab.Home -> Look.DayLine.home
        Tab.Sleep -> "Sleep"
        Tab.Settings -> "Settings"
    }

    // Phone

    @Composable
    override fun Phone(state: AppState, actions: Actions, onTab: (Tab) -> Unit, bars: Bars) = Fonts {
        val today = state.today
        Column(Modifier.fillMaxSize().background(Ground)) {
            Box(Modifier.fillMaxWidth().background(Morning).padding(top = bars.top).height(58.dp)) {
                val title = when (state.tab) {
                    Tab.Home -> today.weekday
                    Tab.Sleep -> "Sleep"
                    Tab.Settings -> if (today.needsSetup) "Set your goals" else "Settings"
                }
                Put(title, 16.dp, 42.dp, t(28, 700, Light))
                Put(if (state.tab == Tab.Home) "${today.dateText}, ${today.percent}% done" else today.dateText, 16.dp, 41.dp, t(14, 400, Dim), Side.End)
            }
            Box(Modifier.weight(1f)) {
                when (state.tab) {
                    Tab.Home -> Home(state, actions)
                    Tab.Sleep -> Tall { SleepView(state) }
                    Tab.Settings -> Page(16.dp) { SettingsRows(Parts, state, actions) }
                }
            }
            Row(Modifier.fillMaxWidth().background(Bar).padding(bottom = bars.bottom).height(60.dp)) {
                Tab.entries.forEach { tab ->
                    val color = if (tab == state.tab) Light else Rest
                    Box(Modifier.weight(1f).fillMaxHeight().tab(tab == state.tab) { onTab(tab) }) {
                        Box(Modifier.fillMaxSize().drawBehind { icon(tab, center.x, color) })
                        BoxWithConstraints(Modifier.fillMaxWidth()) { Put(tabName(tab), maxWidth / 2, 50.dp, t(13, 600, color), Side.Mid) }
                    }
                }
            }
        }
    }

    private val dayIcon = Mark("M0 8V32")
    private val moon = Mark("M8 24A10 10 0 1 1 -1 10A8 8 0 0 0 8 24Z")
    private val sliders = Mark("M-10 14H-1M7 14H10M-10 26H-7M1 26H10")

    private fun DrawScope.icon(tab: Tab, x: Float, color: Color) {
        val u = density
        when (tab) {
            Tab.Home -> {
                with(dayIcon) { draw(x, 0f, u, color, 2.4f) }
                drawCircle(color, 4 * u, Offset(x, 14 * u))
                drawCircle(color, 4 * u, Offset(x, 27 * u))
            }
            Tab.Sleep -> with(moon) { draw(x, 0f, u, color, 2.3f) }
            Tab.Settings -> {
                with(sliders) { draw(x, 0f, u, color, 2.3f) }
                drawCircle(color, 3 * u, Offset(x + 3 * u, 14 * u), style = Stroke(2.3f * u))
                drawCircle(color, 3 * u, Offset(x - 3 * u, 26 * u), style = Stroke(2.3f * u))
            }
        }
    }

    /** At most four things behind and four ahead. Glasses only show when there is room for them. */
    private fun behind(today: Today): List<Event> {
        val other = today.past.filter { it.kind != EventKind.Water }.takeLast(3)
        val water = today.past.filter { it.kind == EventKind.Water }.takeLast(maxOf(0, 3 - other.size))
        return (other + water).sortedBy { it.minute }
    }

    private fun ahead(today: Today): List<Event> {
        val other = today.coming.filter { it.kind != EventKind.Water }.take(2)
        val water = today.coming.filter { it.kind == EventKind.Water }.take(4 - other.size)
        return (water + other).sortedBy { it.minute }
    }

    private fun tall(event: Event) = if (event.kind == EventKind.Woke && event.note.isNotEmpty()) 58.dp else 40.dp

    @Composable
    private fun Home(state: AppState, actions: Actions) = Tall { room ->
        val today = state.today
        val past = behind(today)
        val next = ahead(today)
        val doses = today.supplements
        val upper = past.fold(0.dp) { sum, e -> sum + tall(e) } + 20.dp
        val panel = 218.dp + if (doses.isEmpty()) 0.dp else 56.dp * ((doses.size + 1) / 2)
        val lower = 40.dp * next.size + 24.dp
        val spare = (room - upper - panel - lower).coerceAtLeast(0.dp)

        Column(Modifier.fillMaxWidth().height(upper + spare * 0.35f).background(Morning).drawBehind { line(Apricot, 14.dp.toPx()) }) {
            Spacer(Modifier.height(4.dp + spare * 0.2f))
            past.forEach { event ->
                Box(Modifier.fillMaxWidth().height(tall(event)).drawBehind { drawCircle(Apricot, 5.dp.toPx(), Offset(lineX.toPx(), 18.dp.toPx())) }) {
                    Put(event.time, 16.dp, 23.dp, t(14, 600, Dim))
                    Put(event.title, 96.dp, 23.dp, t(17, 600, Light), room = 250.dp)
                    if (event.kind == EventKind.Woke) Put(event.note, 96.dp, 43.dp, t(14, 400, Dim), room = 250.dp)
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(panel).background(Now)) { NowPanel(state, doses, actions) }
        Column(Modifier.fillMaxWidth().height(lower + spare * 0.65f).background(Night).drawBehind { line(Ahead) }) {
            Spacer(Modifier.height(10.dp + spare * 0.2f))
            next.forEach { event ->
                Box(Modifier.fillMaxWidth().height(40.dp).drawBehind {
                    val at = Offset(lineX.toPx(), 18.dp.toPx())
                    if (event.kind == EventKind.Water) {
                        drawCircle(Night, 12.dp.toPx(), at)
                        drop(at.x, at.y, 9.dp.toPx(), Apricot)
                    } else {
                        drawCircle(Night, 6.dp.toPx(), at)
                        drawCircle(Dim, 5.dp.toPx(), at, style = Stroke(2.dp.toPx()))
                    }
                }) {
                    Put(event.time, 16.dp, 23.dp, t(14, 600, Light))
                    Put(event.title, 96.dp, 23.dp, t(17, 600, Light))
                    Put(event.note, 16.dp, 23.dp, t(14, 400, Dim), Side.End)
                }
            }
        }
    }

    @Composable
    private fun BoxScope.NowPanel(state: AppState, doses: List<SupplementState>, actions: Actions) {
        val today = state.today
        val water = today.water
        Box(Modifier.offset(72.5.dp).size(3.dp, 14.dp).background(Apricot))
        Box(Modifier.offset(43.dp, 12.dp).size(62.dp, 26.dp).background(Apricot, CircleShape))
        Put(today.clock, 74.dp, 30.dp, t(15, 700, Dark), Side.Mid)
        Put(if (water.done) "Water goal reached" else "Water, ${water.note}", 116.dp, 30.dp, t(15, 600, DarkDim), room = 226.dp)
        Row(Modifier.offset(14.dp, 34.dp)) {
            val hero = t(66, 700, Dark, -2.0)
            BasicText(water.amount, Modifier.alignByBaseline(), fitted(water.amount, hero, 118.dp), softWrap = false, maxLines = 1)
            BasicText("of ${water.goal} L", Modifier.padding(start = 10.dp).alignByBaseline(), t(17, 600, DarkDim), softWrap = false, maxLines = 1)
        }
        if (water.canUndo) Undo(Modifier.align(Alignment.TopEnd).padding(end = 16.dp).offset(y = 100.dp).size(60.dp, 48.dp), DarkDim, actions.undo)
        Pill("${water.glassMl} ml", Modifier.align(Alignment.TopEnd).padding(end = 16.dp).offset(y = 50.dp).size(112.dp, 52.dp), Apricot, Dark, drop = true, onClick = actions.drink)
        val on = moving(water.fraction, tween(250))
        Box(Modifier.offset(16.dp, 120.dp).width(if (water.canUndo) 252.dp else 328.dp).height(10.dp).drawBehind { glasses(water.glassesGoal, on) })
        Fact(today.steps.total?.let(Text::number), if (today.steps.total == null) state.stepsHint else "of ${Text.number(today.steps.goal)} steps", 16.dp)
        Fact(today.sleep.night?.let { Text.hours(it.asleepMin) }, if (today.sleep.night == null) state.sleepHint else "of ${Text.hours(today.sleep.goalMin)} asleep", 196.dp)
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 214.dp)) {
            doses.chunked(2).forEach { pair ->
                Row(Modifier.padding(bottom = 8.dp)) {
                    pair.forEachIndexed { i, dose ->
                        if (i > 0) Spacer(Modifier.width(8.dp))
                        Dose(dose, Modifier.weight(1f), actions.toggle)
                    }
                }
            }
        }
    }

    /** Still to take: a filled button. Taken: an outline with a tick, and a tap takes it back. */
    @Composable
    private fun Dose(dose: SupplementState, modifier: Modifier, toggle: (String) -> Unit) = Row(
        modifier.height(48.dp).let { if (dose.taken) it.border(1.5.dp, DarkDim, CircleShape) else it.background(Step, CircleShape) }
            .check(dose.taken, dose.name) { toggle(dose.id) }.padding(horizontal = 18.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (dose.taken) Box(Modifier.padding(end = 8.dp).size(12.dp).drawBehind { with(Tick) { draw(0f, 0f, size.width, Dark, 2.4f) } })
        BasicText(if (dose.taken) "${dose.name} ${Text.clock(dose.takenAt!!)}" else "Take ${dose.name}", style = t(15, 600, Dark), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
    }

    private fun DrawScope.glasses(count: Int, fraction: Float) {
        val n = count.coerceIn(1, 24)
        val gap = 4.dp.toPx()
        val w = (size.width + gap) / n - gap
        val r = CornerRadius(size.height / 2)
        repeat(n) { i ->
            val x = i * (w + gap)
            drawRoundRect(Track, Offset(x, 0f), Size(w, size.height), r)
            val part = (fraction * n - i).coerceIn(0f, 1f)
            if (part > 0.02f) drawRoundRect(Dark, Offset(x, 0f), Size(maxOf(w * part, size.height), size.height), r)
        }
    }

    @Composable
    private fun Fact(number: String?, note: String, x: Dp) {
        Put(number ?: "–", x, 180.dp, t(36, 700, Dark, -1.0), room = 160.dp)
        Put(note, x, 200.dp, t(14, 400, DarkDim), room = 148.dp)
    }

    private fun tint(stage: Stage) = when (stage) {
        Stage.Deep -> Color(0xFF8FC3C6)
        Stage.Rem -> Apricot
        Stage.Light -> Color(0xFF4A7F89)
        Stage.Asleep -> Color(0xFF4A7F89)
        Stage.Awake -> Light
    }

    /** The night as its own line, coloured by stage. */
    @Composable
    private fun NightLine(sleep: SleepState, modifier: Modifier) {
        val night = sleep.night ?: return
        val whole = (night.end - night.start).coerceAtLeast(1).toFloat()
        Box(modifier.fillMaxWidth().height(28.dp).drawBehind {
            drawRect(tint(Stage.Asleep))
            night.parts.forEach { part ->
                val from = (part.start - night.start) / whole * size.width
                val to = (part.end - night.start) / whole * size.width
                drawRect(tint(part.stage), Offset(from, 0f), Size(to - from, size.height))
            }
        })
    }

    @Composable
    private fun SleepView(state: AppState, wide: Boolean = false) {
        val sleep = state.today.sleep
        val night = sleep.night
        Box(Modifier.fillMaxWidth().background(Now).padding(16.dp)) {
            Column {
                BasicText(night?.let { Text.hoursLong(it.asleepMin) } ?: "–", style = t(48, 700, Dark, -1.5), maxLines = 1)
                BasicText(if (night == null) state.sleepHint else "asleep, ${sleep.note}", style = t(15, 400, DarkDim))
            }
        }
        Column(Modifier.padding(16.dp)) {
            if (night?.deepMin != null) {
                if (night.parts.isNotEmpty()) NightLine(sleep, Modifier.padding(bottom = 14.dp))
                Row {
                    listOf(Stage.Deep to night.deepMin, Stage.Rem to night.remMin, Stage.Light to night.lightMin, Stage.Awake to night.awakeMin).forEach { (stage, min) ->
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(10.dp).background(tint(stage), CircleShape))
                                BasicText(if (stage == Stage.Rem) "REM" else stage.name, Modifier.padding(start = 6.dp), t(14, 400, Dim))
                            }
                            BasicText(Text.hours(min ?: 0), style = t(24, 700, Light, -0.5))
                        }
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                BasicText("Last 7 nights", Modifier.weight(1f), t(17, 600, Light))
                BasicText(sleep.average?.let { "average ${Text.hours(it)}" } ?: "fills up as nights come in", style = t(14, 400, Dim))
            }
            Spacer(Modifier.height(12.dp))
            NightBars(sleep, if (wide) 120.dp else 140.dp, Color(0xFF8FC3C6), Apricot, Dim, t(13, 400, Dim), barWidth = 0.5f)
            BasicText(sleep.tip, Modifier.padding(top = 18.dp), t(15, 600, Light))
        }
    }

    // PC

    @Composable
    override fun Pc(state: AppState, actions: Actions, onTab: (Tab) -> Unit) = Fonts {
        val today = state.today
        Column(Modifier.fillMaxSize().background(Ground)) {
            Box(Modifier.fillMaxWidth().height(62.dp).background(Morning)) {
                Put("${today.weekday} ${today.dateText}", 20.dp, 40.dp, t(23, 700, Light))
                Row(Modifier.align(Alignment.TopEnd).padding(end = 10.dp)) {
                    Tab.entries.forEach { tab ->
                        val on = tab == state.tab
                        Box(Modifier.size(92.dp, 62.dp).tab(on) { onTab(tab) }) {
                            Put(tabName(tab), 46.dp, 38.dp, t(16, 600, if (on) Light else Dim), Side.Mid)
                            if (on) Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp).size(36.dp, 4.dp).background(Apricot, CircleShape))
                        }
                    }
                }
            }
            when (state.tab) {
                Tab.Home -> PcHome(state, actions)
                Tab.Sleep -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) { Box(Modifier.width(680.dp)) { Tall { SleepView(state, wide = true) } } }
                Tab.Settings -> Row(Modifier.fillMaxSize()) {
                    Box(Modifier.weight(0.82f)) { Page(20.dp) { SettingsRows(Parts, state, actions, second = false) } }
                    Box(Modifier.weight(1f)) { Page(20.dp) { SettingsRows(Parts, state, actions, first = false) } }
                }
            }
        }
    }

    @Composable
    private fun PcHome(state: AppState, actions: Actions) = BoxWithConstraints(Modifier.fillMaxSize()) {
        val today = state.today
        val water = today.water
        val goals = today.goals
        val from = (minOf(goals.wakeMin, today.minute) / 60 * 60)
        val bed = if (goals.bedMin <= goals.wakeMin) DAY else goals.bedMin
        val to = (maxOf(bed, today.minute) + 59) / 60 * 60
        val left = 160.dp
        val wide = maxWidth - left - 32.dp
        fun x(minute: Int): Dp = left + wide * ((minute - from) / (to - from).toFloat())
        val foot = 92.dp
        val top = 36.dp
        val tall = (maxHeight - foot - top) / 3
        val evening = 18 * 60

        if (evening in from..to) Box(Modifier.offset(x(evening)).width(maxWidth - x(evening)).height(maxHeight - foot).background(Night))
        val every = if (to - from > 18 * 60) 3 else 2
        for (hour in (from / 60 + 1)..(to / 60)) if (hour % every == 0) {
            Put(Text.clock(hour * 60 % DAY), x(hour * 60), 25.dp, t(14, 400, Dim), Side.Mid)
            Box(Modifier.offset(x(hour * 60), top).size(1.dp, maxHeight - foot - top).background(Color(0xFF1B434D)))
        }
        for (i in 1..2) Box(Modifier.offset(0.dp, top + tall * i).fillMaxWidth().height(1.dp).background(Color(0xFF1F4853)))
        Box(Modifier.offset(x(today.minute) - 1.5.dp, top).size(3.dp, maxHeight - foot - top).background(Apricot))

        // Water: what was drunk and what is still planned, on one line
        val mid = top + tall / 2
        PcRow(top, tall, "Water", "${water.amount} L", "of ${water.goal} L")
        val dots = water.drinks.map { it.minute }
        val first = (dots + water.coming).minOrNull()
        if (first != null) Box(Modifier.offset(0.dp, mid - 20.dp).fillMaxWidth().height(40.dp).drawBehind {
            val y = size.height / 2
            val now = x(today.minute).toPx()
            val end = x((dots + water.coming).max()).toPx()
            if (end > now) drawRect(Ahead, Offset(now, y - 1.5.dp.toPx()), Size(end - now, 3.dp.toPx()))
            drawRect(Apricot, Offset(x(first).toPx(), y - 1.5.dp.toPx()), Size((now - x(first).toPx()).coerceAtLeast(0f), 3.dp.toPx()))
            water.coming.filter { it > today.minute + 10 }.forEach {
                val at = x(it).toPx()
                drawCircle(if (it >= evening) Night else Ground, 15.dp.toPx(), Offset(at, y))
                drop(at, y, 13.dp.toPx(), Dim, 2f)
            }
            dots.forEach {
                val at = x(it).toPx()
                drawCircle(Ground, 15.dp.toPx(), Offset(at, y))
                drop(at, y, 15.dp.toPx(), Apricot)
            }
        })

        // Steps by half hour, when the source splits the day up
        PcRow(top + tall, tall, "Steps", today.steps.total?.let(Text::number) ?: "–", "of ${Text.number(today.steps.goal)}")
        val most = today.steps.halfHours.maxOrNull() ?: 0
        if (today.steps.total == null) Put(state.stepsHint, left + 8.dp, top + tall * 1.5f + 5.dp, t(15, 600, Dim))
        else if (most > 0) Box(Modifier.offset(0.dp, top + tall + 14.dp).fillMaxWidth().height(tall - 28.dp).drawBehind {
            today.steps.halfHours.forEachIndexed { i, steps ->
                val minute = i * 30 + 15
                if (steps > 0 && minute in from..to) {
                    val h = (steps / most.toFloat() * size.height).coerceAtLeast(3.dp.toPx())
                    drawRoundRect(Color(0xFF8FC3C6), Offset(x(minute).toPx() - 8.dp.toPx(), size.height - h), Size(16.dp.toPx(), h), CornerRadius(2.dp.toPx()))
                }
            }
        })

        // Sleep, supplements and the evening
        PcRow(top + tall * 2, tall, "Sleep", today.sleep.night?.let { Text.hours(it.asleepMin) } ?: "–", "of ${Text.hours(today.sleep.goalMin)}")
        val events = (today.past + today.coming).filter { it.kind != EventKind.Water }.sortedBy { it.minute }
        val ends = arrayOf((-100).dp, (-100).dp, (-100).dp)
        events.forEach { event ->
            val words = if (event.kind == EventKind.Supplement) "${event.title} taken" else event.title
            val size = (words.length * 8.6f + 30).dp
            val at = minOf(x(event.minute), maxWidth - size)
            val lane = ends.indices.firstOrNull { ends[it] <= at } ?: return@forEach
            ends[lane] = at + size
            val y = top + tall * 2 + 26.dp + ((tall - 44.dp) / 2) * lane
            val past = event.minute <= today.minute
            Box(Modifier.offset(at - 6.dp, y - 6.dp).size(12.dp).drawBehind {
                drawCircle(if (past) Apricot else if (event.minute >= evening) Night else Ground)
                if (!past) drawCircle(Dim, 5.dp.toPx(), style = Stroke(2.dp.toPx()))
            })
            Box(Modifier.offset(at + 10.dp, y - 11.dp).background(if (event.minute >= evening) Night else Ground).padding(horizontal = 2.dp)) {
                Row {
                    BasicText(words, Modifier.alignByBaseline(), t(15, 600, Light), softWrap = false, maxLines = 1)
                }
            }
        }

        // Now: the light panel, with everything there is to press
        Row(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(foot).background(Now).padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(62.dp, 28.dp).background(Apricot, CircleShape), contentAlignment = Alignment.Center) { BasicText(today.clock, style = t(15, 700, Dark)) }
            Column(Modifier.padding(start = 16.dp).weight(1f)) {
                BasicText(if (water.done) "Water goal reached" else "Water, ${water.note}", style = t(19, 700, Dark), maxLines = 1)
                BasicText("${water.glasses} of ${water.glassesGoal} glasses", style = t(14, 400, DarkDim), maxLines = 1)
            }
            today.supplements.take(3).forEach { dose -> Dose(dose, Modifier.padding(end = 10.dp).widthIn(max = 220.dp), actions.toggle) }
            if (water.canUndo) Undo(Modifier.size(64.dp, 48.dp), DarkDim, actions.undo)
            Pill("${water.glassMl} ml", Modifier.size(150.dp, 52.dp), Apricot, Dark, 18, drop = true, onClick = actions.drink)
        }
    }

    @Composable
    private fun PcRow(y: Dp, tall: Dp, name: String, number: String, note: String) {
        val mid = y + tall / 2
        Put(name, 20.dp, mid - 22.dp, t(15, 600, Dim))
        Put(number, 20.dp, mid + 9.dp, t(28, 700, Light, -0.5), room = 128.dp)
        Put(note, 20.dp, mid + 30.dp, t(14, 400, Dim), room = 128.dp)
    }

    // Watch: the bezel is the day, from waking up to bed over 300 degrees, starting lower left

    @Composable
    override fun Watch(today: Today, actions: Actions) = Fonts {
        val water = today.water
        val wake = today.goals.wakeMin
        val bed = if (today.goals.bedMin <= wake) today.goals.bedMin + DAY else today.goals.bedMin
        fun turn(minute: Int) = 120f + 300f * ((minute - wake) / (bed - wake).toFloat()).coerceIn(0f, 1f)
        Box(
            Modifier.size(260.dp).background(Color.Black).drawBehind {
                val u = density
                val r = 113 * u
                fun at(minute: Int): Offset {
                    val a = turn(minute) * PI / 180
                    return Offset(center.x + r * cos(a).toFloat(), center.y + r * sin(a).toFloat())
                }
                fun ring(color: Color, sweep: Float) = drawArc(color, 120f, sweep, false, Offset(center.x - r, center.y - r), Size(r * 2, r * 2), style = Stroke(5 * u, cap = StrokeCap.Round))
                ring(Color(0xFF27474F), 300f)
                ring(Apricot, turn(today.minute) - 120f)
                water.coming.filter { it > today.minute + 15 }.forEach {
                    drawCircle(Color.Black, 7 * u, at(it))
                    drawCircle(Color(0xFF6F9095), 6 * u, at(it), style = Stroke(2.5f * u))
                }
                water.drinks.forEach {
                    drawCircle(Color.Black, 8.5f * u, at(it.minute))
                    drawCircle(Apricot, 6 * u, at(it.minute))
                }
                val now = at(today.minute)
                drawCircle(Color.Black, 13 * u, now)
                drop(now.x, now.y, 12 * u, Light)
            },
        ) {
            Put(water.next?.let { "next ${Text.clock(it)}" } ?: water.note, 130.dp, 70.dp, t(18, 600, Dim), Side.Mid, 160.dp)
            Put("${water.amount} L", 130.dp, 128.dp, t(56, 700, Light, -2.0), Side.Mid, 180.dp)
            Pill("${water.glassMl} ml", Modifier.offset(58.dp, 142.dp).size(144.dp, 58.dp), Apricot, Dark, 22, drop = true, onClick = actions.drink)
            Put("of ${water.goal} L", 130.dp, 226.dp, t(18, 400, Dim), Side.Mid)
        }
    }

    @Composable
    override fun WatchMore(today: Today, actions: Actions) = Fonts {
        Box(Modifier.size(260.dp).background(Color.Black)) {
            WatchPage({
                Put(today.steps.total?.let(Text::number) ?: "–", 138.dp, 84.dp, t(34, 700, Light, -1.0), Side.End, 92.dp)
                Put("steps", 138.dp, 108.dp, t(18, 400, Dim), Side.End)
                Box(Modifier.offset(129.dp, 52.dp).size(3.dp, 62.dp).background(Apricot))
                Put(today.sleep.night?.let { Text.hours(it.asleepMin) } ?: "–", 142.dp, 84.dp, t(34, 700, Light, -1.0), room = 92.dp)
                Put("asleep", 142.dp, 108.dp, t(18, 400, Dim))
            }) {
                today.supplements.forEach { dose ->
                    Box(
                        Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 6.dp).height(64.dp).background(if (dose.taken) Chip else Now, CircleShape)
                            .check(dose.taken, dose.name) { actions.toggle(dose.id) },
                    ) {
                        Put(dose.name, 106.dp, 29.dp, t(20, 700, if (dose.taken) Light else Dark), Side.Mid, 176.dp)
                        Put(if (dose.taken) dose.note else "tap when taken", 106.dp, 50.dp, t(17, 400, if (dose.taken) Dim else DarkDim), Side.Mid)
                    }
                }
            }
        }
    }

    // PC reminder

    @Composable
    override fun Reminder(today: Today, drank: () -> Unit, later: () -> Unit) = Fonts {
        val water = today.water
        Box(Modifier.size(368.dp, 168.dp).background(Now, RoundedCornerShape(18.dp))) {
            Box(Modifier.offset(20.dp, 24.dp).size(52.dp).background(Apricot, CircleShape).drawBehind { drop(center.x, center.y + 2.dp.toPx(), 14.dp.toPx(), Dark) })
            Put("Drink ${water.glassMl} ml", 86.dp, 46.dp, t(23, 700, Dark))
            Put("${water.amount} of ${water.goal} L so far", 86.dp, 70.dp, t(15, 400, DarkDim))
            Pill("Log ${water.glassMl} ml", Modifier.offset(16.dp, 102.dp).size(204.dp, 48.dp), Dark, Color.White, onClick = drank)
            Pill("In 15 min", Modifier.offset(228.dp, 102.dp).size(124.dp, 48.dp), Step, Dark, 16, 600, onClick = later)
        }
    }

    // Settings

    private object Parts : Kit {
        private fun Modifier.line() = drawBehind { drawRect(Color(0xFF1F4853), Offset(0f, size.height - 1.dp.toPx()), Size(size.width, 1.dp.toPx())) }

        @Composable
        override fun Group(title: String, content: @Composable () -> Unit) {
            BasicText(title, Modifier.padding(top = 24.dp, bottom = 6.dp), t(20, 700, Light))
            content()
        }

        @Composable
        private fun Round(sign: String, label: String, onClick: () -> Unit) =
            Pill(sign, Modifier.size(48.dp).semantics { contentDescription = label }, Chip, Light, 22, 600, onClick = onClick)

        @Composable
        override fun Stepper(label: String, value: String, less: () -> Unit, more: () -> Unit) =
            Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).line(), verticalAlignment = Alignment.CenterVertically) {
                BasicText(label, Modifier.weight(1f), t(17, 600, Light))
                Round("−", "Less: $label", less)
                BasicText(value, Modifier.width(88.dp), t(20, 700, Light).copy(textAlign = TextAlign.Center), maxLines = 1)
                Round("+", "More: $label", more)
            }

        @Composable
        override fun Switch(label: String, on: Boolean, set: (Boolean) -> Unit) =
            Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).line().check(on, label, set), verticalAlignment = Alignment.CenterVertically) {
                BasicText(label, Modifier.weight(1f), t(17, 600, Light))
                BasicText(if (on) "On" else "Off", Modifier.padding(end = 10.dp), t(15, 600, Dim))
                Box(
                    Modifier.size(52.dp, 30.dp).background(if (on) Apricot else Ground, CircleShape).border(2.dp, if (on) Apricot else Dim, CircleShape).padding(5.dp),
                    contentAlignment = if (on) Alignment.CenterEnd else Alignment.CenterStart,
                ) { Box(Modifier.size(20.dp).background(if (on) Dark else Dim, CircleShape)) }
            }

        @Composable
        override fun Row(label: String, note: String, button: String?, press: () -> Unit) =
            Row(Modifier.fillMaxWidth().heightIn(min = 58.dp).line().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(end = 8.dp)) {
                    BasicText(label, style = t(17, 600, Light))
                    if (note.isNotEmpty()) BasicText(note, style = t(14, 400, Dim))
                }
                if (button != null) Pill(button, Modifier.size(104.dp, 48.dp), Chip, Light, 15, 600, onClick = press)
            }

        @Composable
        override fun Input(hint: String, button: String, submit: (String) -> Unit) =
            TextInput(hint, t(17, 600, Light), Dim, Modifier.border(1.5.dp, Dim, RoundedCornerShape(14.dp)), submit) {
                Pill(button, Modifier.size(104.dp, 48.dp), Chip, Light, 15, 600, onClick = it)
            }

        @Composable
        override fun Note(text: String) = BasicText(text, Modifier.padding(top = 10.dp), t(14, 400, Dim))

        @Composable
        override fun Looks(state: AppState, pick: (Look) -> Unit) =
            LookList(state, pick, t(18, 700, Light), t(14, 400, Dim)) { on, content ->
                Box(Modifier.border(3.dp, if (on) Apricot else Color.Transparent, RoundedCornerShape(8.dp)).padding(6.dp)) { content() }
            }
    }
}
