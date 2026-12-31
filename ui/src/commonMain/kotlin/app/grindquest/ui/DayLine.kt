package app.grindquest.ui

import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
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
import androidx.compose.ui.text.TextStyle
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
import app.grindquest.core.FoodDay
import app.grindquest.core.GymState
import app.grindquest.core.LiveState
import app.grindquest.core.Look
import app.grindquest.core.Macros
import app.grindquest.core.Rest
import app.grindquest.core.SetState
import app.grindquest.core.SleepState
import app.grindquest.core.Stage
import app.grindquest.core.SupplementState
import app.grindquest.core.Text
import app.grindquest.core.Today
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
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
    override val darkBottom = true
    override fun darkTop(tab: Tab, page: String) = true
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
        Tab.Workout -> "Workout"
        Tab.Food -> "Food"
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
                    Tab.Workout -> gymTitle(state)
                    Tab.Food -> foodTitle(state)
                    Tab.Sleep -> "Sleep"
                    Tab.Settings -> if (today.needsSetup) "Set your goals" else "Settings"
                }
                val live = today.gym.live
                Put(title, 16.dp, 42.dp, t(28, 700, Light), room = 220.dp)
                Put(
                    when (state.tab) {
                        Tab.Home -> "${today.dateText}, ${today.percent}% done"
                        Tab.Workout -> if (live == null) today.gym.note else elapsed(live.start)
                        Tab.Food -> Text.date(foodDay(state).date)
                        else -> today.dateText
                    }, 16.dp, 41.dp, t(14, 400, Dim), Side.End,
                )
            }
            Box(Modifier.weight(1f)) {
                when (state.tab) {
                    Tab.Home -> Home(state, actions) { onTab(Tab.Food) }
                    Tab.Workout -> {
                        val live = today.gym.live
                        if (live != null && training(state)) {
                            val form = rememberForm(live, actions)
                            Tall { room ->
                                Column(Modifier.fillMaxWidth().heightIn(min = room).background(Night)) {
                                    Lifting(live, form, actions)
                                    Others(live, form)
                                    Box(Modifier.padding(16.dp)) { LiveEnd(Parts, live, form, actions) }
                                }
                            }
                        } else Page(16.dp) { GymRows(Parts, state, actions) }
                    }
                    Tab.Food -> if (atFoodDay(state)) Tall { room -> Food(FoodNav(state, actions), today, room) } else Page(16.dp) { FoodRows(Parts, state, actions) }
                    Tab.Sleep -> Tall { SleepView(state) }
                    Tab.Settings -> Page(16.dp) { SettingsRows(Parts, state, actions) }
                }
            }
            if (bars.typing) Spacer(Modifier.height(bars.bottom))
            else Row(Modifier.fillMaxWidth().background(Bar).padding(bottom = bars.bottom).height(60.dp)) {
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

    private val weights = Mark("M-12 17V23M-7.5 13V27M7.5 13V27M12 17V23M-7.5 20H7.5")
    private val fork = Mark("M-10 9V15A3.5 3.5 0 0 0 -3 15V9M-6.500 9V31M7 31V9C3 11 2 16 2.500 21H7")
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
            Tab.Workout -> with(weights) { draw(x, 0f, u, color, 2.6f) }
            Tab.Food -> with(fork) { draw(x, 0f, u, color, 2.3f) }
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
    private fun Home(state: AppState, actions: Actions, toFood: () -> Unit) = Tall { room ->
        val today = state.today
        val past = behind(today)
        val next = ahead(today)
        val doses = today.supplements
        val upper = past.fold(0.dp) { sum, e -> sum + tall(e) } + 20.dp
        val panel = 284.dp + if (doses.isEmpty()) 0.dp else 56.dp * ((doses.size + 1) / 2)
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
        Box(Modifier.fillMaxWidth().height(panel).background(Now)) { NowPanel(state, doses, actions, toFood) }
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
    private fun BoxScope.NowPanel(state: AppState, doses: List<SupplementState>, actions: Actions, toFood: () -> Unit) {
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
        val food = today.food.today
        Box(Modifier.offset(0.dp, 210.dp).fillMaxWidth().height(62.dp).press("Open food", onClick = toFood)) {
            Fact(if (food.empty) null else food.amount, if (food.empty) "Nothing eaten yet" else "of ${food.goal} kcal", 16.dp, 34.dp)
            Fact(if (food.empty) null else "${food.protein.grams} g", if (food.empty) "Tap to add food" else "protein, ${food.protein.note}", 196.dp, 34.dp)
        }
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 280.dp)) {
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
    private fun Fact(number: String?, note: String, x: Dp, y: Dp = 180.dp) {
        Put(number ?: "–", x, y, t(36, 700, Dark, -1.0), room = 160.dp)
        Put(note, x, y + 20.dp, t(14, 400, DarkDim), room = 148.dp)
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

    // Workout: the sets are stops on the line, and the rest is the stretch between two of them

    private fun DrawScope.stop(y: Float, done: Boolean, ground: Color) {
        val at = Offset(lineX.toPx(), y)
        if (done) {
            drawCircle(Apricot, 10.dp.toPx(), at)
            with(Tick) { draw(at.x - 5.dp.toPx(), at.y - 5.dp.toPx(), 10.dp.toPx(), Dark, 2.4f) }
        } else {
            drawCircle(ground, 7.dp.toPx(), at)
            drawCircle(Dim, 5.dp.toPx(), at, style = Stroke(2.dp.toPx()))
        }
    }

    @Composable
    private fun Lifting(live: LiveState, form: Form, actions: Actions) {
        val lift = form.lift
        if (lift == null) {
            Column(Modifier.fillMaxWidth().background(Ground).padding(horizontal = 16.dp, vertical = 28.dp)) {
                BasicText(if (live.lifts.isEmpty()) "Add an exercise to begin" else "Every set is done", style = t(24, 700, Light))
                if (live.allSets > 0) BasicText("${Text.sets(live.doneSets)} in this workout", Modifier.padding(top = 4.dp), t(15, 400, Dim))
            }
            return
        }
        val now = form.set?.number ?: (lift.sets.size + 1)
        val left = restLeft(live.rest)
        Column(Modifier.fillMaxWidth().background(Ground).drawBehind { line(Apricot, 26.dp.toPx()) }) {
            Box(Modifier.fillMaxWidth().height(46.dp)) {
                Put(lift.lift.name, 96.dp, 36.dp, t(24, 700, Light), room = if (form.plates == null) 248.dp else 150.dp)
                form.plates?.let { Put(it, 16.dp, 35.dp, t(14, 400, Dim), Side.End, 100.dp) }
            }
            lift.sets.filter { it.number < now }.forEach { Stop(it, Ground, form) }
            Pause(live, form, left, actions)
        }
        if (form.set != null) Current(form)
        Column(Modifier.fillMaxWidth().background(Night).drawBehind { line(Ahead) }) {
            Spacer(Modifier.height(6.dp))
            lift.sets.filter { it.number > now }.forEach { Stop(it, Night, form) }
        }
    }

    @Composable
    private fun Stop(set: SetState, ground: Color, form: Form) = Box(
        Modifier.fillMaxWidth().height(if (set.done) 46.dp else 38.dp).drawBehind { stop(size.height / 2, set.done, ground) }
            .let { if (set.done) it.press("Change set ${set.number}") { form.pick(form.lift!!.lift.id, set.number) } else it },
    ) {
        val y = if (set.done) 29.dp else 24.dp
        Put("Set ${set.number}", 16.dp, y, t(14, 600, Dim))
        Put(if (set.kg == 0.0) set.text else "${Text.kg(set.kg)} kg × ${set.reps}", 96.dp, y, t(if (set.done) 20 else 16, if (set.done) 700 else 600, Light))
        set.last?.let { Put("last ${it.text}", 16.dp, y, t(14, 400, Dim), Side.End) }
    }

    @Composable
    private fun Pause(live: LiveState, form: Form, left: Long, actions: Actions) {
        val resting = left > 0
        val part = fraction(live.rest, left)
        Box(Modifier.fillMaxWidth().height(if (resting) 176.dp else 116.dp).drawBehind {
            if (!resting) return@drawBehind
            val x = lineX.toPx()
            val from = 14.dp.toPx()
            val to = size.height - 20.dp.toPx()
            drawRect(Ground, Offset(x - 3.dp.toPx(), 0f), Size(6.dp.toPx(), size.height))
            drawRect(Apricot, Offset(x - 1.5.dp.toPx(), 0f), Size(3.dp.toPx(), from))
            drawLine(Ahead, Offset(x, from), Offset(x, to), 10.dp.toPx(), StrokeCap.Round)
            drawLine(Apricot, Offset(x, from), Offset(x, from + (to - from) * part), 10.dp.toPx(), StrokeCap.Round)
        }) {
            if (resting) {
                Put(Text.timer(left, down = true), 94.dp, 74.dp, t(80, 700, Light, -3.0), room = 250.dp)
                Put("rest left of ${total(live.rest)}", 96.dp, 100.dp, t(15, 400, Dim))
                Row(Modifier.offset(96.dp, 112.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pill("+15 s", Modifier.size(76.dp, 48.dp), Chip, Light, 15, 600) { actions.gym { moveRest(15) } }
                    Pill("Skip", Modifier.size(76.dp, 48.dp), Chip, Light, 15, 600) { actions.gym { skipRest() } }
                }
            } else {
                Put(form.title, 94.dp, 70.dp, t(64, 700, Light, -2.0), room = 250.dp)
                Put("${live.doneSets} of ${live.allSets} sets done", 96.dp, 96.dp, t(15, 400, Dim))
            }
        }
    }

    @Composable
    private fun Current(form: Form) = Column(Modifier.fillMaxWidth().background(Now).padding(bottom = 14.dp)) {
        Box(Modifier.fillMaxWidth().height(48.dp).drawBehind {
            line(Apricot, to = 30.dp.toPx())
            drawCircle(Now, 12.dp.toPx(), Offset(lineX.toPx(), 30.dp.toPx()))
            drawCircle(Dark, 9.dp.toPx(), Offset(lineX.toPx(), 30.dp.toPx()), style = Stroke(3.dp.toPx()))
        }) {
            Put(form.title, 16.dp, 35.dp, t(14, 700, Dark))
            Put(if (form.editing) "Change it" else "Up next", 96.dp, 36.dp, t(17, 700, Dark))
            form.set?.last?.let { Put("last ${it.text}", 16.dp, 35.dp, t(14, 400, DarkDim), Side.End) }
        }
        Row(Modifier.padding(start = 96.dp, end = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Dial(Text.kg(form.kg), "kg", Modifier.weight(1.08f), form.lessKg, form.moreKg) { style -> NumberField(form.kg, "Weight in kg", style, Modifier.fillMaxWidth(), form.setKg) }
            Dial("${form.reps}", "reps", Modifier.weight(1f), form.fewer, form.more) { style -> NumberField(form.reps.toDouble(), "Reps", style, Modifier.fillMaxWidth()) { form.setReps(it.toInt()) } }
        }
        Row(Modifier.padding(start = 96.dp, end = 16.dp, top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (form.editing) Pill("Take back", Modifier.weight(1f).height(48.dp), Step, Dark, 15, 600, onClick = form.undo)
            Pill(if (form.editing) "Save" else "Done, start rest", Modifier.weight(1f).height(48.dp), Apricot, Dark, 16, onClick = form.save)
        }
    }

    @Composable
    private fun Dial(value: String, unit: String, modifier: Modifier, less: () -> Unit, more: () -> Unit, field: @Composable (TextStyle) -> Unit) =
        Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth().height(58.dp).background(Step, RoundedCornerShape(14.dp)), verticalAlignment = Alignment.CenterVertically) {
                Hold("−", "Less $unit", Dark, Modifier.width(36.dp).fillMaxHeight(), less)
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { field(t(if (value.length > 4) 17 else if (value.length > 2) 21 else 26, 700, Dark, -0.5).copy(textAlign = TextAlign.Center)) }
                Hold("+", "More $unit", Dark, Modifier.width(36.dp).fillMaxHeight(), more)
            }
            BasicText(unit, Modifier.padding(top = 3.dp), t(14, 400, DarkDim))
        }

    @Composable
    private fun Hold(sign: String, label: String, ink: Color, modifier: Modifier, step: () -> Unit) {
        val (source, pressed, click) = rememberHold(step)
        Box(modifier.pressable(source, click).semantics { contentDescription = label }, contentAlignment = Alignment.Center) { BasicText(sign, style = t(if (pressed) 28 else 24, 600, ink)) }
    }

    @Composable
    private fun Others(live: LiveState, form: Form) = Column(Modifier.fillMaxWidth().background(Night).drawBehind { line(Ahead) }) {
        live.lifts.filter { it.lift.id != form.lift?.lift?.id }.forEach { lift ->
            Box(Modifier.fillMaxWidth().height(44.dp).drawBehind { stop(size.height / 2, lift.done, Night) }.press("Do ${lift.lift.name}") { form.pick(lift.lift.id, 0) }) {
                Put(Text.sets(lift.sets.size), 16.dp, 27.dp, t(14, 600, Dim))
                Put(lift.lift.name, 96.dp, 27.dp, t(16, 600, if (lift.done) Dim else Light), room = 150.dp)
                Put(if (lift.done) "done" else lift.sets.first().last?.let { "last ${it.text}" } ?: "", 16.dp, 27.dp, t(14, 400, Dim), Side.End)
            }
        }
    }

    // Food: the meals are stops on the line, and the light panel says what is left

    @Composable
    private fun Food(nav: FoodNav, today: Today, room: Dp) = Column(Modifier.fillMaxWidth().heightIn(min = room).background(Night)) {
        Turns(nav, Modifier.background(Ground))
        Left(nav.day)
        Stops(nav, today)
        Spacer(Modifier.height(16.dp))
    }

    @Composable
    private fun Turns(nav: FoodNav, modifier: Modifier) = Row(modifier.fillMaxWidth().height(60.dp).padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Turn("‹", "The day before", nav.earlier)
        BasicText(nav.day.label, Modifier.weight(1f), t(18, 700, Light).copy(textAlign = TextAlign.Center), maxLines = 1)
        Turn("›", "The day after", nav.later)
    }

    @Composable
    private fun Turn(sign: String, label: String, go: (() -> Unit)?) =
        if (go == null) Spacer(Modifier.size(48.dp)) else Pill(sign, Modifier.size(48.dp).semantics { contentDescription = label }, Chip, Light, 22, 600, onClick = go)

    @Composable
    private fun Left(day: FoodDay) = Column(Modifier.fillMaxWidth().background(Now).padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp)) {
        val gap = day.goals.kcal - day.kcal
        Row {
            BasicText(if (gap >= 0) Text.number(gap) else day.amount, Modifier.alignByBaseline(), t(60, 700, Dark, -2.0), maxLines = 1)
            BasicText(
                if (day.empty) "kcal for the day" else if (gap >= 0) "kcal left of ${day.goal}" else "kcal, ${Text.number(-gap)} over", Modifier.padding(start = 10.dp).alignByBaseline(), t(16, 600, DarkDim), maxLines = 1,
            )
        }
        Fill(day.fraction, 10.dp, Modifier.padding(top = 4.dp, bottom = 14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            day.macros.forEach { macro ->
                Column(Modifier.weight(1f)) {
                    BasicText(macro.name, style = t(14, 600, DarkDim), maxLines = 1)
                    BasicText("${macro.grams} g", style = t(24, 700, Dark, -0.5), maxLines = 1)
                    Fill(macro.fraction, 6.dp, Modifier.padding(vertical = 4.dp))
                    BasicText(if (day.empty) "of ${macro.goal} g" else macro.note, style = t(14, 400, DarkDim), maxLines = 1)
                }
            }
        }
    }

    @Composable
    private fun Fill(fraction: Float, height: Dp, modifier: Modifier) {
        val on = moving(fraction, tween(250))
        Box(modifier.fillMaxWidth().height(height).drawBehind {
            val r = CornerRadius(size.height / 2)
            drawRoundRect(Track, cornerRadius = r)
            if (on > 0.01f) drawRoundRect(Dark, size = Size(maxOf(size.width * on, size.height), size.height), cornerRadius = r)
        })
    }

    @Composable
    private fun Stops(nav: FoodNav, today: Today) = nav.day.slots.forEach { meal ->
        val past = nav.later != null || meal.slot <= today.food.slot
        Column(Modifier.fillMaxWidth().drawBehind { line(if (past) Apricot else Ahead) }) {
            Box(Modifier.fillMaxWidth().height(60.dp).drawBehind { stop(30.dp.toPx(), meal.eaten.isNotEmpty(), Night) }) {
                Put(meal.eaten.firstOrNull()?.let { Text.clock(it.minute) } ?: "", 16.dp, 35.dp, t(14, 600, Dim))
                Put(meal.slot.title, 96.dp, 36.dp, t(19, 700, Light), room = 100.dp)
                if (meal.eaten.isNotEmpty()) Put("${Text.number(meal.kcal)} kcal", 96.dp, 35.dp, t(14, 600, Dim), Side.End)
                Pill("Add", Modifier.align(Alignment.CenterEnd).padding(end = 16.dp).size(68.dp, 48.dp).semantics { contentDescription = "Add to ${meal.slot.title.lowercase()}" }, Chip, Light, 15, 600) { nav.add(meal.slot) }
            }
            meal.eaten.forEach { item ->
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).press("Change it") { nav.change(item) }.padding(start = 96.dp, end = 16.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(end = 10.dp)) {
                        BasicText(item.what.food.name, style = t(16, 600, Light), maxLines = 2, overflow = TextOverflow.Ellipsis)
                        BasicText(item.what.amount, style = t(14, 400, Dim), maxLines = 1)
                    }
                    BasicText(Text.number(item.what.kcal), style = t(17, 700, Light), maxLines = 1)
                }
            }
        }
    }

    // PC

    @Composable
    private fun PcFood(state: AppState, actions: Actions) {
        if (atFoodDay(state)) Row(Modifier.fillMaxSize()) {
            val nav = FoodNav(state, actions)
            Column(Modifier.weight(1f).fillMaxHeight()) { Turns(nav, Modifier); Left(nav.day) }
            Box(Modifier.weight(1f).fillMaxHeight().background(Night)) { Tall { Spacer(Modifier.height(8.dp)); Stops(nav, state.today) } }
        } else Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) { Box(Modifier.width(560.dp)) { Page(20.dp) { FoodRows(Parts, state, actions) } } }
    }

    @Composable
    private fun PcWorkout(state: AppState, actions: Actions) {
        val live = state.today.gym.live
        if (live != null && training(state)) Row(Modifier.fillMaxSize()) {
            val form = rememberForm(live, actions)
            Box(Modifier.weight(1.1f)) { Tall { room -> Column(Modifier.fillMaxWidth().heightIn(min = room).background(Night)) { Lifting(live, form, actions) } } }
            Box(Modifier.weight(1f).fillMaxHeight().background(Night)) {
                Tall {
                    Spacer(Modifier.height(16.dp))
                    Others(live, form)
                    Box(Modifier.padding(16.dp)) { LiveEnd(Parts, live, form, actions) }
                }
            }
        }
        else if (oneColumn(state)) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) { Box(Modifier.width(560.dp)) { Page(20.dp) { GymRows(Parts, state, actions) } } }
        else Row(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f)) { Page(20.dp) { GymRows(Parts, state, actions, second = false) } }
            Box(Modifier.weight(1f)) { Page(20.dp) { GymRows(Parts, state, actions, first = false) } }
        }
    }

    @Composable
    override fun Pc(state: AppState, actions: Actions, onTab: (Tab) -> Unit) = Fonts {
        val today = state.today
        Column(Modifier.fillMaxSize().background(Ground)) {
            Box(Modifier.fillMaxWidth().height(62.dp).background(Morning)) {
                val live = today.gym.live
                val title = when (state.tab) {
                    Tab.Workout -> gymTitle(state) + if (live == null) "" else ", ${elapsed(live.start)}"
                    Tab.Food -> foodTitle(state)
                    else -> "${today.weekday} ${today.dateText}"
                }
                Put(title, 20.dp, 40.dp, t(23, 700, Light), room = 490.dp)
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
                Tab.Home -> PcHome(state, actions) { onTab(Tab.Food) }
                Tab.Workout -> PcWorkout(state, actions)
                Tab.Food -> PcFood(state, actions)
                Tab.Sleep -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) { Box(Modifier.width(680.dp)) { Tall { SleepView(state, wide = true) } } }
                Tab.Settings -> Row(Modifier.fillMaxSize()) {
                    Box(Modifier.weight(0.82f)) { Page(20.dp) { SettingsRows(Parts, state, actions, second = false) } }
                    Box(Modifier.weight(1f)) { Page(20.dp) { SettingsRows(Parts, state, actions, first = false) } }
                }
            }
        }
    }

    @Composable
    private fun PcHome(state: AppState, actions: Actions, toFood: () -> Unit) = BoxWithConstraints(Modifier.fillMaxSize()) {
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
        val tall = (maxHeight - foot - top) / 4
        val evening = 18 * 60

        if (evening in from..to) Box(Modifier.offset(x(evening)).width(maxWidth - x(evening)).height(maxHeight - foot).background(Night))
        val every = if (to - from > 18 * 60) 3 else 2
        for (hour in (from / 60 + 1)..(to / 60)) if (hour % every == 0) {
            Put(Text.clock(hour * 60 % DAY), x(hour * 60), 25.dp, t(14, 400, Dim), Side.Mid)
            Box(Modifier.offset(x(hour * 60), top).size(1.dp, maxHeight - foot - top).background(Color(0xFF1B434D)))
        }
        for (i in 1..3) Box(Modifier.offset(0.dp, top + tall * i).fillMaxWidth().height(1.dp).background(Color(0xFF1F4853)))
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

        // Meals where they were eaten, as wide apart as their names need
        val food = today.food.today
        PcRow(top + tall, tall, "Food", if (food.empty) "–" else food.amount, "of ${food.goal} kcal")
        Box(Modifier.offset(0.dp, top + tall).size(left - 12.dp, tall).press("Open food", onClick = toFood))
        if (food.empty) Put("Nothing logged yet", left + 8.dp, top + tall * 1.5f + 5.dp, t(15, 600, Dim))
        var free = left
        food.slots.filter { it.eaten.isNotEmpty() }.sortedBy { it.eaten.first().minute }.forEach { meal ->
            val at = maxOf(minOf(x(meal.eaten.first().minute), maxWidth - 130.dp), free + 8.dp)
            free = at + 112.dp
            Box(Modifier.offset(at - 6.dp, top + tall * 1.5f - 15.dp).size(12.dp).background(Apricot, CircleShape))
            Put(meal.slot.title, at + 12.dp, top + tall * 1.5f - 4.dp, t(15, 600, Light))
            Put("${Text.number(meal.kcal)} kcal", at + 12.dp, top + tall * 1.5f + 15.dp, t(14, 400, Dim))
        }

        // Steps by half hour, when the source splits the day up
        PcRow(top + tall * 2, tall, "Steps", today.steps.total?.let(Text::number) ?: "–", "of ${Text.number(today.steps.goal)}")
        val most = today.steps.halfHours.maxOrNull() ?: 0
        if (today.steps.total == null) Put(state.stepsHint, left + 8.dp, top + tall * 2.5f + 5.dp, t(15, 600, Dim))
        else if (most > 0) Box(Modifier.offset(0.dp, top + tall * 2 + 12.dp).fillMaxWidth().height(tall - 24.dp).drawBehind {
            today.steps.halfHours.forEachIndexed { i, steps ->
                val minute = i * 30 + 15
                if (steps > 0 && minute in from..to) {
                    val h = (steps / most.toFloat() * size.height).coerceAtLeast(3.dp.toPx())
                    drawRoundRect(Color(0xFF8FC3C6), Offset(x(minute).toPx() - 8.dp.toPx(), size.height - h), Size(16.dp.toPx(), h), CornerRadius(2.dp.toPx()))
                }
            }
        })

        // Sleep, supplements and the evening
        PcRow(top + tall * 3, tall, "Sleep", today.sleep.night?.let { Text.hours(it.asleepMin) } ?: "–", "of ${Text.hours(today.sleep.goalMin)}")
        val events = (today.past + today.coming).filter { it.kind != EventKind.Water && it.kind != EventKind.Food }.sortedBy { it.minute }
        val ends = arrayOf((-100).dp, (-100).dp, (-100).dp)
        events.forEach { event ->
            val words = if (event.kind == EventKind.Supplement) "${event.title} taken" else event.title
            val size = (words.length * 8.6f + 30).dp
            val at = minOf(x(event.minute), maxWidth - size)
            val lane = ends.indices.firstOrNull { ends[it] <= at } ?: return@forEach
            ends[lane] = at + size
            val y = top + tall * 3 + 18.dp + ((tall - 36.dp) / 2) * lane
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
    override fun Scan(sheet: ScanSheet) = Fonts { ScanRows(Parts, sheet) }

    @Composable
    override fun WatchFood(today: Today, actions: Actions) = Fonts {
        Box(Modifier.size(260.dp).background(Color.Black)) { WatchFoodPage(Wrist, today.food, actions) }
    }

    @Composable
    override fun WatchGym(today: Today, actions: Actions) = Fonts {
        Box(Modifier.size(260.dp).background(Color.Black)) { WatchGymPage(Wrist, today.gym, actions) }
    }

    private object Wrist : WatchKit {
        @Composable
        override fun Food(day: FoodDay) = Box(Modifier.fillMaxWidth().height(172.dp)) {
            val gap = day.goals.kcal - day.kcal
            Put(if (gap >= 0) Text.number(gap) else day.amount, 130.dp, 82.dp, t(56, 700, Light, -2.0), Side.Mid, 180.dp)
            Put(if (gap >= 0) "kcal left of ${day.goal}" else "kcal, ${Text.number(-gap)} over", 130.dp, 106.dp, t(18, 400, Dim), Side.Mid, 200.dp)
            Box(Modifier.offset(40.dp, 118.dp).size(180.dp, 8.dp).drawBehind {
                val r = CornerRadius(size.height / 2)
                drawRoundRect(Color(0xFF27474F), cornerRadius = r)
                if (day.fraction > 0.01f) drawRoundRect(Apricot, size = Size(maxOf(size.width * day.fraction, size.height), size.height), cornerRadius = r)
            })
            Put("Protein ${day.protein.text}", 130.dp, 154.dp, t(18, 600, Light), Side.Mid, 200.dp)
        }

        @Composable
        override fun Head(title: String, note: String) = Box(Modifier.fillMaxWidth().height(100.dp)) {
            Put(title, 130.dp, 60.dp, t(27, 700, Light, -0.5), Side.Mid, 180.dp)
            Put(note, 130.dp, 84.dp, t(18, 400, Dim), Side.Mid, 206.dp)
        }

        @Composable
        override fun Choice(title: String, note: String, strong: Boolean, press: () -> Unit) = Box(
            Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 6.dp).height(64.dp).background(if (strong) Apricot else Chip, CircleShape).press(onClick = press),
        ) {
            Put(title, 106.dp, 29.dp, t(20, 700, if (strong) Dark else Light), Side.Mid, 176.dp)
            Put(note, 106.dp, 50.dp, t(17, 400, if (strong) Dark else Dim), Side.Mid, 170.dp)
        }

        /** The bezel holds the sets of this exercise, one stretch each. */
        @Composable
        override fun Set(form: Form) {
            val sets = form.lift?.sets.orEmpty()
            Box(Modifier.size(260.dp).drawBehind {
                val r = 124 * density
                val each = 360f / sets.size.coerceAtLeast(1)
                sets.forEachIndexed { i, set ->
                    val color = if (set.done) Apricot else if (set.number == form.set?.number) Light else Color(0xFF27474F)
                    drawArc(color, -90f + each * i + 4, each - 8, false, Offset(center.x - r, center.y - r), Size(r * 2, r * 2), style = Stroke(5 * density, cap = StrokeCap.Round))
                }
            })
            Put(form.lift?.lift?.name ?: "", 130.dp, 42.dp, t(19, 700, Light), Side.Mid, 150.dp)
            Put(form.title + if (form.beat.isEmpty()) "" else ", ${form.beat}", 130.dp, 62.dp, t(16, 400, Dim), Side.Mid, 180.dp)
            Number(Text.kg(form.kg), "kg", 70.dp, form.lessKg, form.moreKg)
            Number("${form.reps}", "reps", 122.dp, form.fewer, form.more)
            Pill(if (form.editing) "Save" else "Done", Modifier.offset(65.dp, 176.dp).size(130.dp, 52.dp), Apricot, Dark, 21, onClick = form.save)
        }

        @Composable
        private fun Number(value: String, unit: String, y: Dp, less: () -> Unit, more: () -> Unit) {
            Hold("−", "Less $unit", Light, Modifier.offset(22.dp, y).size(56.dp, 50.dp), less)
            Hold("+", "More $unit", Light, Modifier.offset(182.dp, y).size(56.dp, 50.dp), more)
            Row(Modifier.offset(74.dp, y + 2.dp).size(112.dp, 48.dp), horizontalArrangement = Arrangement.Center) {
                BasicText(value, Modifier.alignByBaseline(), t(if (value.length > 4) 27 else 34, 700, Light, -1.0), softWrap = false)
                BasicText(unit, Modifier.padding(start = 5.dp).alignByBaseline(), t(17, 400, Dim), softWrap = false)
            }
        }

        @Composable
        override fun Rest(rest: Rest, left: Long, form: Form, longer: () -> Unit, skip: () -> Unit) {
            val part = fraction(rest, left)
            Box(Modifier.size(260.dp).drawBehind {
                val r = 121 * density
                fun ring(color: Color, sweep: Float) = drawArc(color, -90f, sweep, false, Offset(center.x - r, center.y - r), Size(r * 2, r * 2), style = Stroke(9 * density, cap = StrokeCap.Round))
                ring(Color(0xFF27474F), 360f)
                ring(Apricot, 360f * part)
            })
            Put("rest left of ${total(rest)}", 130.dp, 62.dp, t(17, 400, Dim), Side.Mid)
            Put(Text.timer(left, down = true), 130.dp, 128.dp, t(66, 700, Light, -2.5), Side.Mid, 196.dp)
            Put(form.next, 130.dp, 156.dp, t(17, 600, Dim), Side.Mid, 206.dp)
            Pill("+15 s", Modifier.offset(54.dp, 170.dp).size(74.dp, 50.dp), Chip, Light, 18, 600, onClick = longer)
            Pill("Skip", Modifier.offset(132.dp, 170.dp).size(74.dp, 50.dp), Chip, Light, 18, 600, onClick = skip)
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
        override fun Row(label: String, note: String, button: String?, open: (() -> Unit)?, press: () -> Unit) =
            Row(Modifier.fillMaxWidth().heightIn(min = 58.dp).line().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).let { if (open != null) it.press(onClick = open) else it }.padding(end = 8.dp)) {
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
        override fun Field(value: String, hint: String, set: (String) -> Unit) = TextLine(value, hint, t(18, 600, Light), Dim, Modifier.padding(top = 10.dp).border(1.5.dp, Dim, RoundedCornerShape(14.dp)), set)

        @Composable
        override fun Button(text: String, strong: Boolean, modifier: Modifier, press: () -> Unit) =
            Pill(text, modifier.height(50.dp), if (strong) Apricot else Chip, if (strong) Dark else Light, 16, if (strong) 700 else 600, onClick = press)

        @Composable
        override fun Choice(options: List<String>, chosen: Int, pick: (Int) -> Unit) = Wrapped {
            options.forEachIndexed { i, text ->
                val on = i == chosen
                Box(Modifier.height(48.dp).option(on) { pick(i) }.background(if (on) Now else Chip, CircleShape).padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
                    BasicText(text, style = t(15, 600, if (on) Dark else Light), maxLines = 1)
                }
            }
        }

        @Composable
        override fun Line(label: String, unit: String, value: String, set: (String) -> Unit) =
            Row(Modifier.fillMaxWidth().heightIn(min = 58.dp).line(), verticalAlignment = Alignment.CenterVertically) {
                BasicText(label, Modifier.weight(1f).padding(end = 8.dp), t(17, 600, Light))
                Box(Modifier.size(96.dp, 48.dp).border(1.5.dp, Dim, RoundedCornerShape(14.dp)).padding(horizontal = 12.dp), contentAlignment = Alignment.CenterEnd) {
                    NumberInput(value, label, t(20, 700, Light).copy(textAlign = TextAlign.End), Modifier.fillMaxWidth(), set)
                }
                BasicText(unit, Modifier.width(44.dp).padding(start = 8.dp), t(14, 400, Dim), maxLines = 1)
            }

        @Composable
        override fun Amount(value: Double, unit: String, less: () -> Unit, more: () -> Unit, set: (Double) -> Unit) =
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp).height(72.dp).background(Now, RoundedCornerShape(18.dp)), verticalAlignment = Alignment.CenterVertically) {
                Hold("−", "Less", Dark, Modifier.width(64.dp).fillMaxHeight(), less)
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.Center) {
                    Box(Modifier.alignByBaseline()) { NumberField(value, "Amount", t(38, 700, Dark, -1.0), Modifier.width(IntrinsicSize.Min), set) }
                    BasicText(unit, Modifier.padding(start = 8.dp).alignByBaseline(), t(16, 600, DarkDim), softWrap = false, maxLines = 1)
                }
                Hold("+", "More", Dark, Modifier.width(64.dp).fillMaxHeight(), more)
            }

        @Composable
        override fun Facts(of: Macros) = Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
            listOf("kcal" to of.kcal, "protein" to of.protein, "carbs" to of.carbs, "fat" to of.fat).forEachIndexed { i, (name, value) ->
                Column(Modifier.weight(1f)) {
                    BasicText(Text.number(value.roundToInt()) + if (i > 0) " g" else "", style = t(23, 700, Light, -0.5), maxLines = 1)
                    BasicText(name, style = t(14, 400, Dim), maxLines = 1)
                }
            }
        }

        /** The week as a piece of the line lying down. */
        @Composable
        override fun Week(gym: GymState) {
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                gym.days.forEachIndexed { i, trained ->
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.fillMaxWidth().height(28.dp).drawBehind {
                            drawRect(Ahead, Offset(0f, center.y - 1.5.dp.toPx()), Size(size.width, 3.dp.toPx()))
                            if (trained) {
                                drawCircle(Apricot, 11.dp.toPx())
                                with(Tick) { draw(center.x - 5.dp.toPx(), center.y - 5.dp.toPx(), 10.dp.toPx(), Dark, 2.4f) }
                            } else {
                                drawCircle(Ground, 7.dp.toPx())
                                drawCircle(Dim, 5.dp.toPx(), style = Stroke(2.dp.toPx()))
                            }
                        })
                        BasicText(DAYS[i], Modifier.padding(top = 4.dp), t(14, if (trained) 600 else 400, if (trained) Light else Dim), maxLines = 1)
                    }
                }
            }
            BasicText(gym.line, style = t(14, 400, Dim))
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
