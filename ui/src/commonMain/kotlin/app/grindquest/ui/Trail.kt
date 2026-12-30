package app.grindquest.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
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
import app.grindquest.core.FoodDay
import app.grindquest.core.GymState
import app.grindquest.core.LiveState
import app.grindquest.core.Look
import app.grindquest.core.Macros
import app.grindquest.core.Plates
import app.grindquest.core.Rest
import app.grindquest.core.SetState
import app.grindquest.core.SleepState
import app.grindquest.core.SlotState
import app.grindquest.core.SupplementState
import app.grindquest.core.Text
import app.grindquest.core.Today
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt

/** Daylight pixel art. Everything logged moves the hiker up today's mountain. */
internal object TrailTheme : Theme {
    private val Ink = Color(0xFF1C2333)
    private val White = Color.White
    private val Muted = Color(0xFF566077)
    private val Red = Color(0xFFE23A34)
    private val RedLight = Color(0xFFFF8178)
    private val RedDark = Color(0xFFA81F22)
    private val RedText = Color(0xFFB3221F)
    private val Track = Color(0xFFDFE5EA)
    private val Line = Color(0xFFCDD4DC)
    private val Grass = Color(0xFF3B8C55)
    private val DeepGrass = Color(0xFF2F7548)
    private val Shade = Color(0xFFC3CBD6)
    private val NavOff = Color(0xFFC5CCD9)

    override val ground = Grass
    override val accent = Red
    override val darkBottom = true
    override fun darkTop(tab: Tab, page: String) = tab != Tab.Home && (tab != Tab.Food || FoodPage.of(page).kind != FoodPage.Kind.Day)
    override val reminderWidth = 376
    override val reminderHeight = 190

    private val Family = staticCompositionLocalOf<FontFamily> { error("Trail font not loaded") }

    @Composable
    private fun Fonts(content: @Composable () -> Unit) {
        val font = family("jersey15" to FontWeight.Normal)
        CompositionLocalProvider(Family provides font, content = content)
    }

    @Composable
    private fun t(size: Number, color: Color = Ink) = type(Family.current, size, 400, color)

    // The building blocks: a panel with stepped corners, a button with a lower edge, bars and pips

    private fun DrawScope.box(fill: Color, border: Color = Ink, x: Float = 0f, y: Float = 0f, w: Float = size.width, h: Float = size.height) {
        val p = 4.dp.toPx().roundToInt().toFloat()
        drawRect(border, Offset(x + p, y), Size(w - 2 * p, h))
        drawRect(border, Offset(x, y + p), Size(w, h - 2 * p))
        drawRect(fill, Offset(x + p, y + p), Size(w - 2 * p, h - 2 * p))
    }

    private fun Modifier.panel(fill: Color = White, border: Color = Ink) = drawBehind { box(fill, border) }

    @Composable
    private fun Push(
        text: String, modifier: Modifier, size: Number = 26, fill: Color = Red, ink: Color = White, edge: Color = RedDark, border: Color = Ink, onClick: () -> Unit,
    ) {
        val (source, pressed) = rememberPress()
        Box(
            modifier.drawBehind {
                box(fill, border)
                val p = 4.dp.toPx()
                if (!pressed) drawRect(edge, Offset(p, this.size.height - p - 5.dp.toPx()), Size(this.size.width - 2 * p, 5.dp.toPx()))
            }.pressable(source, onClick).padding(bottom = if (pressed) 0.dp else 5.dp, top = if (pressed) 3.dp else 0.dp),
            contentAlignment = Alignment.Center,
        ) { BasicText(text, style = t(size, ink), maxLines = 1, softWrap = false) }
    }

    @Composable
    private fun Quiet(text: String, modifier: Modifier, size: Number = 24, onClick: () -> Unit) = Push(text, modifier, size, White, Ink, Shade, Ink, onClick)

    @Composable
    private fun Meter(fraction: Float, modifier: Modifier) = Box(
        modifier.drawBehind {
            val b = 3.dp.toPx()
            val on = ((size.width - 2 * b) * fraction).roundToInt().toFloat()
            drawRect(Ink)
            drawRect(Track, Offset(b, b), Size(size.width - 2 * b, size.height - 2 * b))
            drawRect(Red, Offset(b, b), Size(on, size.height - 2 * b))
            drawRect(RedLight, Offset(b, b), Size(on, b))
        },
    )

    /** One pip a glass, filled one by one. A part of a glass fills a part of its pip. */
    @Composable
    private fun Pips(count: Int, fraction: Float, modifier: Modifier) {
        val n = count.coerceIn(1, 24)
        val on = moving(fraction * n, tween(240, easing = LinearEasing))
        Box(modifier.drawBehind {
            val gap = 3.5.dp.toPx()
            val w = (size.width + gap) / n - gap
            repeat(n) { i ->
                val x = i * (w + gap)
                drawRect(Track, Offset(x, 0f), Size(w, size.height))
                val part = w * (on - i).coerceIn(0f, 1f)
                if (part > 0.5f) {
                    drawRect(Red, Offset(x, 0f), Size(part, size.height))
                    drawRect(RedLight, Offset(x, 0f), Size(part, 3.dp.toPx()))
                }
            }
        })
    }

    @Composable
    private fun Picture(image: ImageBitmap, unit: Dp, modifier: Modifier = Modifier) =
        Box(modifier.size(unit * image.width, unit * image.height).drawBehind { pixels(image, 0, 0, unit.toPx().roundToInt().coerceAtLeast(1)) })

    @Composable
    private fun Flask(fraction: Float, unit: Dp, modifier: Modifier = Modifier, dark: Boolean = false) {
        val level = if (fraction >= 1f) 10 else (fraction * 10).toInt()
        Picture(remember(level, dark) { Art.flask(level, dark) }, unit, modifier)
    }

    private fun icon(dose: SupplementState) = if (dose.id == "creatine") Art.tub else Art.capsule

    @Composable
    private fun Divide() = Box(Modifier.fillMaxWidth().height(2.dp).background(Line))

    @Composable
    private fun Undo(modifier: Modifier, onClick: () -> Unit) = Box(modifier.press("Undo the last drink", onClick = onClick), contentAlignment = Alignment.Center) {
        BasicText("Undo", style = t(22, RedText).copy(textDecoration = TextDecoration.Underline))
    }

    private fun tabName(tab: Tab) = when (tab) {
        Tab.Home -> Look.Trail.home
        Tab.Workout -> "Workout"
        Tab.Food -> "Food"
        Tab.Sleep -> "Sleep"
        Tab.Settings -> "Settings"
    }

    /** Today's mountain, with the hiker walking to wherever the day has got to. */
    @Composable
    private fun Scene(percent: Int, modifier: Modifier) = BoxWithConstraints(modifier.clipToBounds()) {
        val density = LocalDensity.current
        val px = with(density) { 4.dp.toPx() }.roundToInt().coerceAtLeast(1)
        val wide = with(density) { maxWidth.toPx() }
        val cells = ceil(wide / px).toInt().let { it + it % 2 }.coerceIn(90, 400)
        val hill = remember(cells) { Mountain(cells) }
        val still = LocalStill.current
        val place = remember { Animatable(percent / 100f) }
        LaunchedEffect(percent) {
            val to = percent / 100f
            if (still) place.snapTo(to)
            else place.animateTo(to, tween((abs(to - place.value) * 6000).toInt().coerceIn(200, 1200), easing = LinearEasing))
        }
        Box(Modifier.fillMaxSize().drawBehind {
            val left = ((size.width - cells * px) / 2).roundToInt()
            pixels(hill.picture, left, 0, px)
            val now = place.value
            hill.trail.forEach { (x, y, q) -> if (q < now) drawRect(PALETTE.getValue('r'), Offset((left + x * px).toFloat(), (y * px).toFloat()), Size(px.toFloat(), px.toFloat())) }
            val (hx, hy) = hill.at(now.toDouble())
            val pose = if (place.isRunning) intArrayOf(1, 0, 2, 0)[(now * 160).toInt() % 4] else 0
            pixels(Art.hiker[pose], left + (hx.roundToInt() - 7) * px, (hy.roundToInt() - 16) * px, px)
        })
    }

    // Phone

    @Composable
    override fun Phone(state: AppState, actions: Actions, onTab: (Tab) -> Unit, bars: Bars) = Fonts {
        val today = state.today
        Column(Modifier.fillMaxSize().background(Grass)) {
            Box(Modifier.weight(1f)) {
                when (state.tab) {
                    Tab.Home -> Home(state, actions, bars.top) { onTab(Tab.Food) }
                    Tab.Workout -> Workout(state, actions, bars.top)
                    Tab.Food -> Food(state, actions, bars.top)
                    Tab.Sleep -> Tall {
                        Box(Modifier.fillMaxWidth()) {
                            NightScene(Modifier.fillMaxWidth().height(224.dp))
                            Put("Sleep", 16.dp, bars.top + 38.dp, t(32, White))
                            Put(today.dateShort, 16.dp, bars.top + 38.dp, t(22, White), Side.End)
                            Column(Modifier.padding(top = 212.dp, start = 8.dp, end = 8.dp, bottom = 8.dp)) { SleepPanels(state) }
                        }
                    }
                    Tab.Settings -> Column {
                        Box(Modifier.fillMaxWidth().background(DeepGrass).padding(top = bars.top).height(52.dp)) {
                            Put(if (today.needsSetup) "Set your goals" else "Settings", 16.dp, 37.dp, t(32, White))
                            Put(today.dateText, 16.dp, 37.dp, t(22, White), Side.End)
                        }
                        Page(8.dp, 8.dp) { SettingsRows(Parts, state, actions) }
                    }
                }
            }
            if (bars.typing) Spacer(Modifier.height(bars.bottom))
            else Row(Modifier.fillMaxWidth().background(Ink).padding(horizontal = 3.dp).padding(bottom = bars.bottom).height(56.dp), verticalAlignment = Alignment.CenterVertically) {
                Tab.entries.forEach { tab -> NavTab(tab, tab == state.tab, Modifier.weight(1f), White, Ink, NavOff, 20) { onTab(tab) } }
            }
        }
    }

    @Composable
    private fun NavTab(tab: Tab, on: Boolean, modifier: Modifier, fill: Color, ink: Color, off: Color, size: Int = 22, onClick: () -> Unit) =
        Box(modifier.height(52.dp).tab(on, onClick).padding(horizontal = 1.dp, vertical = 4.dp).let { if (on) it.panel(fill, fill) else it }, contentAlignment = Alignment.Center) {
            BasicText(tabName(tab), style = t(size, if (on) ink else off), maxLines = 1, softWrap = false)
        }

    @Composable
    private fun Home(state: AppState, actions: Actions, top: Dp, toFood: () -> Unit) = Tall { room ->
        val today = state.today
        val deep = today.sleep.stages != null
        val habits = 114.dp + 72.dp + 72.dp + (if (deep) 76 else 62).dp + 54.dp * today.supplements.size + 12.dp
        val week = 104.dp
        val scene = (room - habits - week - 20.dp).coerceIn(272.dp, 296.dp)
        Box(Modifier.fillMaxWidth()) {
            Scene(today.percent, Modifier.fillMaxWidth().height(scene + 28.dp))
            Put(today.weekday, 16.dp, top + 38.dp, t(32))
            Put(today.dateShort, 16.dp, top + 38.dp, t(22), Side.End)
            Meter(today.percent / 100f, Modifier.offset(16.dp, top + 48.dp).size(148.dp, 16.dp))
            Put(if (today.percent >= 100) "Summit reached" else "${today.percent}% climbed", 16.dp, top + 88.dp, t(21))
            Column(Modifier.padding(top = scene, start = 8.dp, end = 8.dp)) {
                Column(Modifier.fillMaxWidth().panel().padding(horizontal = 14.dp, vertical = 6.dp)) {
                    WaterRow(today, actions, narrow = true)
                    Divide()
                    FoodRow(today, toFood)
                    Divide()
                    StepsRow(state)
                    Divide()
                    SleepRow(state)
                    today.supplements.forEach { Divide(); DoseRow(it, actions) }
                }
                Spacer(Modifier.height(8.dp))
                WeekPanel(today, Modifier.fillMaxWidth().height(week))
                Spacer(Modifier.height(8.dp))
            }
        }
    }

    @Composable
    private fun WaterRow(today: Today, actions: Actions, narrow: Boolean) {
        val water = today.water
        Box(Modifier.fillMaxWidth().height(112.dp)) {
            Flask(water.fraction, 4.dp, Modifier.offset(0.dp, 8.dp))
            Put("Water", 60.dp, 28.dp, t(24))
            Row(Modifier.offset(60.dp, 24.dp)) {
                BasicText(water.amount, Modifier.alignByBaseline(), t(44), softWrap = false)
                BasicText("of ${water.goal} L", Modifier.padding(start = 10.dp).alignByBaseline(), t(24, Muted), softWrap = false)
            }
            Push(water.add, Modifier.align(Alignment.TopEnd).offset(y = 6.dp).size(if (narrow) 114.dp else 124.dp, 52.dp), 28, onClick = actions.drink)
            Pips(water.glassesGoal, water.fraction, Modifier.fillMaxWidth().offset(y = 70.dp).height(14.dp))
            Put(water.note, 0.dp, 104.dp, t(21, Muted))
            if (water.canUndo) Undo(Modifier.align(Alignment.BottomEnd).offset(y = 8.dp).size(64.dp, 44.dp), actions.undo)
        }
    }

    @Composable
    private fun FoodRow(today: Today, open: () -> Unit) {
        val day = today.food.today
        Box(Modifier.fillMaxWidth().height(70.dp).press("Open food", onClick = open)) {
            Picture(Art.food, 4.dp, Modifier.offset(0.dp, 10.dp))
            Figure(if (day.empty) null else day.amount, if (day.empty) "Nothing eaten yet" else "kcal", 38.dp)
            if (!day.empty) Put("${day.protein.grams} g protein", 0.dp, 37.dp, t(21, Muted), Side.End, 96.dp)
            Meter(day.fraction, Modifier.offset(y = 47.dp).padding(start = 60.dp).fillMaxWidth().height(14.dp))
        }
    }

    @Composable
    private fun StepsRow(state: AppState) {
        val steps = state.today.steps
        Box(Modifier.fillMaxWidth().height(70.dp)) {
            Picture(Art.steps, 4.dp, Modifier.offset(0.dp, 10.dp))
            Figure(steps.total?.let(Text::number), if (steps.total == null) state.stepsHint else "of ${Text.number(steps.goal)} steps", 38.dp)
            Meter(steps.fraction, Modifier.offset(y = 47.dp).padding(start = 60.dp).fillMaxWidth().height(14.dp))
        }
    }

    @Composable
    private fun SleepRow(state: AppState) {
        val sleep = state.today.sleep
        Box(Modifier.fillMaxWidth().height(if (sleep.stages != null) 74.dp else 60.dp)) {
            Picture(Art.sleep, 4.dp, Modifier.offset(0.dp, if (sleep.stages != null) 12.dp else 8.dp))
            Figure(sleep.night?.let { Text.hours(it.asleepMin) }, if (sleep.night == null) state.sleepHint else "of ${Text.hours(sleep.goalMin)} asleep", 38.dp)
            sleep.stages?.let { Put(it, 60.dp, 63.dp, t(21)) }
        }
    }

    @Composable
    private fun Figure(number: String?, note: String, y: Dp) = Row(Modifier.offset(60.dp, y - 32.dp)) {
        BasicText(number ?: "–", Modifier.alignByBaseline(), t(38), softWrap = false)
        BasicText(note, Modifier.padding(start = 10.dp).alignByBaseline(), t(23, Muted), softWrap = false, maxLines = 1)
    }

    @Composable
    private fun DoseRow(dose: SupplementState, actions: Actions) =
        Box(Modifier.fillMaxWidth().height(52.dp).check(dose.taken, dose.name) { actions.toggle(dose.id) }) {
            Picture(icon(dose), 4.dp, Modifier.offset(0.dp, 6.dp))
            Put(dose.name, 60.dp, 34.dp, t(26), room = 130.dp)
            Put(dose.note, 36.dp, 33.dp, t(21, Muted), Side.End)
            if (dose.taken) Picture(Art.tick, 3.dp, Modifier.align(Alignment.CenterEnd))
            else Box(Modifier.align(Alignment.CenterEnd).size(28.dp).panel(White, Muted))
        }

    @Composable
    private fun WeekPanel(today: Today, modifier: Modifier) = Row(modifier.panel().padding(horizontal = 8.dp)) {
        today.week.forEach { day ->
            Column(Modifier.weight(1f).padding(top = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                val raised = (day.percent ?: 0) >= 100
                Picture(if (raised) Art.flagDone else Art.flagGrey, 4.dp)
                BasicText(day.label, Modifier.padding(top = 4.dp), t(21, if (day.isToday) RedText else Ink), maxLines = 1)
                BasicText(day.percent?.let { "$it%" } ?: "–", style = t(20, if (day.isToday) RedText else Muted), maxLines = 1)
            }
        }
    }

    @Composable
    private fun NightScene(modifier: Modifier) = BoxWithConstraints(modifier.clipToBounds()) {
        val density = LocalDensity.current
        val px = with(density) { 4.dp.toPx() }.roundToInt().coerceAtLeast(1)
        val cells = ceil(with(density) { maxWidth.toPx() } / px).toInt().coerceIn(60, 400)
        val art = remember(cells) { nightCamp(cells) }
        Box(Modifier.fillMaxSize().drawBehind { pixels(art, 0, 0, px) })
    }

    @Composable
    private fun SleepPanels(state: AppState) {
        LastNight(state, Modifier.fillMaxWidth())
        Spacer(Modifier.height(8.dp))
        Nights(state.today.sleep, Modifier.fillMaxWidth())
    }

    @Composable
    private fun LastNight(state: AppState, modifier: Modifier) {
        val sleep = state.today.sleep
        val night = sleep.night
        Column(modifier.panel().padding(horizontal = 16.dp, vertical = 10.dp)) {
            Row {
                BasicText(night?.let { Text.hours(it.asleepMin) } ?: "–", Modifier.alignByBaseline(), t(44))
                BasicText(if (night == null) state.sleepHint else "asleep, ${sleep.note}", Modifier.padding(start = 10.dp).alignByBaseline(), t(22, Muted), maxLines = 1)
            }
            if (night?.deepMin != null) {
                val all = (night.asleepMin + (night.awakeMin ?: 0)).coerceAtLeast(1)
                listOf("Deep" to night.deepMin, "REM" to night.remMin, "Light" to night.lightMin, "Awake" to night.awakeMin).forEach { (name, min) ->
                    Row(Modifier.height(32.dp), verticalAlignment = Alignment.CenterVertically) {
                        BasicText(name, Modifier.width(64.dp), t(22))
                        Pips(20, (min ?: 0) / all.toFloat(), Modifier.weight(1f).height(12.dp))
                        BasicText(Text.hours(min ?: 0), Modifier.width(56.dp), t(22).copy(textAlign = TextAlign.End))
                    }
                }
            }
        }
    }

    @Composable
    private fun Nights(sleep: SleepState, modifier: Modifier) = Column(modifier.panel().padding(horizontal = 16.dp, vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BasicText("Last 7 nights", Modifier.weight(1f), t(24))
            BasicText(sleep.average?.let { "average ${Text.hours(it)}" } ?: "fills up in time", style = t(21, Muted))
        }
        Spacer(Modifier.height(8.dp))
        NightBars(sleep, 88.dp, PALETTE.getValue('2'), Red, Ink, t(20, Muted), barWidth = 0.55f, step = 4.dp)
        BasicText(sleep.tip, Modifier.padding(top = 8.dp), t(21))
    }

    // Workout

    private val Embers = Color(0xFFFFE9E2)
    private val Outline = Color(0xFF1C2D44)

    /** The hiker sits by the fire for as long as the rest lasts, and stands when it's time to lift. */
    @Composable
    private fun CampScene(sitting: Boolean, modifier: Modifier, wide: Boolean = false) = BoxWithConstraints(modifier.clipToBounds()) {
        val density = LocalDensity.current
        val px = with(density) { 4.dp.toPx() }.roundToInt().coerceAtLeast(1)
        val cells = ceil(with(density) { maxWidth.toPx() } / px).toInt().coerceIn(60, 600)
        val camp = remember(cells, wide) { Camp(cells, wide) }
        val still = LocalStill.current
        val frame = remember { mutableIntStateOf(0) }
        LaunchedEffect(sitting, still) { while (sitting && !still) { delay(250); frame.intValue = 1 - frame.intValue } }
        Box(Modifier.fillMaxSize().drawBehind {
            val top = size.height.roundToInt() - Camp.HEIGHT * px
            drawRect(PALETTE.getValue('1'))
            pixels(camp.picture, 0, top, px)
            if (sitting) pixels(Art.sit, (camp.middle - 5) * px, top + 37 * px, px) else pixels(Art.hiker[0], (camp.middle - 5) * px, top + 35 * px, px)
            pixels(Art.fire[frame.intValue], (camp.middle + 11) * px, top + 43 * px, px)
        })
    }

    @Composable
    private fun Workout(state: AppState, actions: Actions, top: Dp) {
        val gym = state.today.gym
        val live = gym.live
        when {
            live != null && training(state) -> Tall {
                val form = rememberForm(live, actions)
                val left = restLeft(live.rest)
                Box(Modifier.fillMaxWidth()) {
                    CampScene(left > 0, Modifier.fillMaxWidth().height(top + 220.dp))
                    Put(live.name, 16.dp, top + 38.dp, t(32, White), room = 220.dp)
                    Put(elapsed(live.start), 16.dp, top + 38.dp, t(22, White), Side.End)
                    Box(Modifier.offset(0.dp, top)) { Timer(live, form, left, actions) }
                    Column(Modifier.padding(top = top + 208.dp, start = 8.dp, end = 8.dp)) {
                        Lifting(live, form, Modifier.fillMaxWidth(), bar = true)
                        Others(live, form, Modifier.fillMaxWidth().padding(top = 8.dp))
                        LiveEnd(Parts, live, form, actions)
                    }
                }
            }
            oneColumn(state) -> Column {
                Box(Modifier.fillMaxWidth().background(DeepGrass).padding(top = top).height(52.dp)) { Put(gymTitle(state), 16.dp, 37.dp, t(32, White)) }
                Page(8.dp, 8.dp) { GymRows(Parts, state, actions) }
            }
            else -> Tall {
                Box(Modifier.fillMaxWidth()) {
                    CampScene(true, Modifier.fillMaxWidth().height(top + 220.dp))
                    Put("Workout", 16.dp, top + 38.dp, t(32, White))
                    Put(gym.note, 16.dp, top + 38.dp, t(22, White), Side.End)
                    Column(Modifier.padding(top = top + 200.dp, start = 8.dp, end = 8.dp, bottom = 8.dp)) { GymRows(Parts, state, actions) }
                }
            }
        }
    }

    /** The big figure over the camp: the rest that is left, or which set is next. */
    @Composable
    private fun Timer(live: LiveState, form: Form, left: Long, actions: Actions) {
        val resting = left > 0
        val big = if (resting) Text.timer(left, down = true) else form.title
        val style = t(88, White)
        val edge = with(LocalDensity.current) { 8.dp.toPx() }
        Put(big, 16.dp, 112.dp, style.copy(color = Outline, drawStyle = Stroke(edge, join = StrokeJoin.Round)), room = if (resting) 150.dp else 176.dp)
        Put(big, 16.dp, 112.dp, style, room = if (resting) 150.dp else 176.dp)
        if (resting) {
            Put("rest left", 176.dp, 90.dp, t(23, White))
            Put("of ${total(live.rest)}", 176.dp, 112.dp, t(23, White))
            Box(Modifier.fillMaxWidth()) {
                Quiet("Skip", Modifier.align(Alignment.TopEnd).padding(end = 16.dp).offset(y = 64.dp).size(74.dp, 48.dp)) { actions.gym { skipRest() } }
                Quiet("+15 s", Modifier.align(Alignment.TopEnd).padding(end = 16.dp).offset(y = 116.dp).size(74.dp, 48.dp)) { actions.gym { moveRest(15) } }
            }
        } else if (form.lift != null && form.set != null) {
            Put("of ${form.lift.sets.size}", 204.dp, 104.dp, t(28, White))
        }
    }

    @Composable
    private fun Lifting(live: LiveState, form: Form, modifier: Modifier, bar: Boolean) = Column(modifier.panel().padding(4.dp)) {
        val lift = form.lift
        if (lift == null) {
            BasicText(if (live.lifts.isEmpty()) "Add an exercise to begin" else "All ${live.allSets} sets done", Modifier.padding(horizontal = 12.dp, vertical = 14.dp), t(32))
            return@Column
        }
        Box(Modifier.fillMaxWidth().height(44.dp)) {
            Put(lift.lift.name, 12.dp, 30.dp, t(32), room = if (form.plates == null) 310.dp else 196.dp)
            form.plates?.let { Put(it, 12.dp, 29.dp, t(21, Muted), Side.End, 136.dp) }
        }
        if (bar) Bar(form, Modifier.align(Alignment.CenterHorizontally).padding(bottom = 4.dp))
        lift.sets.forEachIndexed { i, set ->
            when {
                set.number == form.set?.number -> Current(form)
                set.done -> {
                    if (i > 0 && lift.sets[i - 1].number != form.set?.number) Divide()
                    SetRow(set, Modifier.press("Change set ${set.number}") { form.pick(lift.lift.id, set.number) })
                }
                else -> SetRow(set, Modifier)
            }
        }
    }

    @Composable
    private fun Bar(form: Form, modifier: Modifier) {
        val side = (if (form.plates == null) null else Plates.side(form.kg)) ?: return
        Picture(remember(side) { Art.barbell(side) }, 4.dp, modifier)
    }

    @Composable
    private fun SetRow(set: SetState, modifier: Modifier) = Box(modifier.fillMaxWidth().height(if (set.done) 44.dp else 40.dp)) {
        val ink = if (set.done) Ink else Muted
        Put("Set ${set.number}", 12.dp, 28.dp, t(23, ink))
        Put(set.text, 72.dp, 28.dp, t(28, ink))
        set.last?.let { Put("last ${it.text}", if (set.done) 48.dp else 12.dp, 28.dp, t(21, Muted), Side.End) }
        if (set.done) Picture(Art.tick, 2.5.dp, Modifier.align(Alignment.CenterEnd).padding(end = 12.dp))
    }

    @Composable
    private fun Current(form: Form) = Column(Modifier.fillMaxWidth().background(Embers).padding(horizontal = 12.dp).padding(bottom = 8.dp)) {
        Box(Modifier.fillMaxWidth().height(38.dp)) {
            Put(form.title, 0.dp, 28.dp, t(26))
            Put(form.beat, 0.dp, 27.dp, t(23, RedText), Side.End)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Dial(Text.kg(form.kg), "kg", Modifier.weight(1.08f), form.lessKg, form.moreKg) { style -> NumberField(form.kg, "Weight in kg", style, Modifier.width(IntrinsicSize.Min), form.setKg) }
            Dial("${form.reps}", "reps", Modifier.weight(1f), form.fewer, form.more) { style -> NumberField(form.reps.toDouble(), "Reps", style, Modifier.width(IntrinsicSize.Min)) { form.setReps(it.toInt()) } }
        }
        Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (form.editing) Quiet("Take back", Modifier.weight(1f).height(48.dp), 25, form.undo)
            Push(if (form.editing) "Save" else "Set done", Modifier.weight(1f).height(48.dp), 25, onClick = form.save)
        }
    }

    @Composable
    private fun Dial(value: String, unit: String, modifier: Modifier, less: () -> Unit, more: () -> Unit, field: @Composable (TextStyle) -> Unit) =
        Row(modifier.height(52.dp).panel(), verticalAlignment = Alignment.CenterVertically) {
            Hold("−", "Less $unit", Ink, Modifier.width(42.dp).fillMaxHeight(), less)
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.Center) {
                Box(Modifier.alignByBaseline()) { field(t(if (value.length > 4) 28 else 36)) }
                BasicText(unit, Modifier.padding(start = 4.dp).alignByBaseline(), t(18, Muted), softWrap = false)
            }
            Hold("+", "More $unit", Ink, Modifier.width(42.dp).fillMaxHeight(), more)
        }

    @Composable
    private fun Hold(sign: String, label: String, ink: Color, modifier: Modifier, step: () -> Unit) {
        val (source, pressed, click) = rememberHold(step)
        Box(modifier.pressable(source, click).semantics { contentDescription = label }, contentAlignment = Alignment.Center) { BasicText(sign, style = t(if (pressed) 40 else 34, ink)) }
    }

    @Composable
    private fun Others(live: LiveState, form: Form, modifier: Modifier) {
        val others = live.lifts.filter { it.lift.id != form.lift?.lift?.id }
        if (others.isNotEmpty()) Column(modifier.panel().padding(horizontal = 16.dp, vertical = 6.dp)) {
            others.forEach { lift ->
                Box(Modifier.fillMaxWidth().height(44.dp).press("Do ${lift.lift.name}") { form.pick(lift.lift.id, 0) }) {
                    Put(lift.lift.name, 0.dp, 29.dp, t(24, if (lift.done) Muted else Ink), room = 162.dp)
                    Put(lift.note, 0.dp, 29.dp, t(21, Muted), Side.End, 136.dp)
                }
            }
        }
    }

    // Food

    @Composable
    private fun Meadow(modifier: Modifier, wide: Boolean = false) = BoxWithConstraints(modifier.clipToBounds()) {
        val density = LocalDensity.current
        val px = with(density) { 4.dp.toPx() }.roundToInt().coerceAtLeast(1)
        val cells = ceil(with(density) { maxWidth.toPx() } / px).toInt().coerceIn(60, 600)
        val art = remember(cells, wide) { meadow(cells, wide) }
        Box(Modifier.fillMaxSize().drawBehind {
            val top = size.height.roundToInt() - MEADOW * px
            drawRect(PALETTE.getValue('S'))
            pixels(art, 0, top, px)
            pixels(Art.sit, ((if (wide) cells * 2 / 3 else cells * 3 / 5) - 14) * px, top + 36 * px, px)
        })
    }

    @Composable
    private fun Food(state: AppState, actions: Actions, top: Dp) {
        if (!atFoodDay(state)) Column {
            Box(Modifier.fillMaxWidth().background(DeepGrass).padding(top = top).height(52.dp)) { Put(foodTitle(state), 16.dp, 37.dp, t(32, White)) }
            Page(8.dp, 8.dp) { FoodRows(Parts, state, actions) }
        } else Tall {
            val nav = FoodNav(state, actions)
            Box(Modifier.fillMaxWidth()) {
                Meadow(Modifier.fillMaxWidth().height(top + 204.dp))
                Put("Food", 16.dp, top + 38.dp, t(32))
                Put(Text.day(foodDay(state).date), 16.dp, top + 38.dp, t(22), Side.End)
                Column(Modifier.padding(top = top + 188.dp, start = 8.dp, end = 8.dp, bottom = 8.dp)) {
                    Plate(nav, Modifier.fillMaxWidth())
                    nav.day.slots.forEach { Meal(it, nav, Modifier.fillMaxWidth().padding(top = 8.dp)) }
                }
            }
        }
    }

    /** The day in numbers. */
    @Composable
    private fun Plate(nav: FoodNav, modifier: Modifier) = Column(modifier.panel().padding(horizontal = 14.dp, vertical = 10.dp)) {
        val day = nav.day
        Row(verticalAlignment = Alignment.CenterVertically) {
            Turn("‹", "The day before", nav.earlier)
            BasicText(day.label, Modifier.weight(1f), t(26).copy(textAlign = TextAlign.Center), maxLines = 1)
            Turn("›", "The day after", nav.later)
        }
        Box(Modifier.fillMaxWidth().height(50.dp)) {
            Row {
                BasicText(if (day.empty) "–" else day.amount, Modifier.alignByBaseline(), t(50), softWrap = false)
                BasicText(if (day.empty) "Nothing logged yet" else "of ${day.goal} kcal", Modifier.padding(start = 10.dp).alignByBaseline(), t(23, Muted), softWrap = false, maxLines = 1)
            }
            if (!day.empty) Put(day.note, 0.dp, 37.dp, t(23), Side.End, 110.dp)
        }
        Meter(day.fraction, Modifier.fillMaxWidth().height(18.dp))
        Spacer(Modifier.height(6.dp))
        day.macros.forEach { macro ->
            Row(Modifier.height(32.dp), verticalAlignment = Alignment.CenterVertically) {
                BasicText(macro.name, Modifier.width(74.dp), t(23), maxLines = 1)
                Meter(macro.fraction, Modifier.weight(1f).height(14.dp))
                BasicText(macro.text, Modifier.width(106.dp), t(22, Muted).copy(textAlign = TextAlign.End), maxLines = 1, softWrap = false)
            }
        }
    }

    @Composable
    private fun Turn(sign: String, label: String, go: (() -> Unit)?) =
        if (go == null) Spacer(Modifier.size(48.dp)) else Quiet(sign, Modifier.size(48.dp).semantics { contentDescription = label }, 30, go)

    @Composable
    private fun Meal(meal: SlotState, nav: FoodNav, modifier: Modifier) = Column(modifier.panel().padding(start = 14.dp, end = 10.dp, top = 6.dp, bottom = 6.dp)) {
        Row(Modifier.height(52.dp), verticalAlignment = Alignment.CenterVertically) {
            BasicText(meal.slot.title, Modifier.weight(1f), t(28), maxLines = 1)
            if (meal.eaten.isNotEmpty()) BasicText("${Text.number(meal.kcal)} kcal", Modifier.padding(end = 12.dp), t(23, Muted), maxLines = 1)
            Quiet("Add", Modifier.size(76.dp, 48.dp).semantics { contentDescription = "Add to ${meal.slot.title.lowercase()}" }) { nav.add(meal.slot) }
        }
        meal.eaten.forEach { item ->
            Divide()
            Row(Modifier.fillMaxWidth().heightIn(min = 50.dp).press("Change it") { nav.change(item) }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(end = 8.dp)) {
                    BasicText(item.what.food.name, style = t(24), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    BasicText(item.what.amount, style = t(20, Muted), maxLines = 1)
                }
                BasicText(Text.number(item.what.kcal), Modifier.padding(end = 4.dp), t(24), maxLines = 1)
            }
        }
    }

    // PC

    @Composable
    private fun PcFood(state: AppState, actions: Actions) {
        if (atFoodDay(state)) {
            val nav = FoodNav(state, actions)
            Meadow(Modifier.fillMaxWidth().height(216.dp), wide = true)
            Row(Modifier.fillMaxSize().padding(start = 12.dp, end = 12.dp, top = 192.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Plate(nav, Modifier.weight(1f))
                Box(Modifier.weight(1f)) { Tall { nav.day.slots.forEach { Meal(it, nav, Modifier.fillMaxWidth().padding(bottom = 8.dp)) } } }
            }
        } else Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.fillMaxWidth().height(60.dp).background(DeepGrass))
            Box(Modifier.width(560.dp)) { Page(12.dp) { FoodRows(Parts, state, actions) } }
        }
    }

    @Composable
    private fun PcWorkout(state: AppState, actions: Actions) {
        val live = state.today.gym.live
        Box(Modifier.fillMaxSize()) {
            if (live != null && training(state)) {
                val form = rememberForm(live, actions)
                val left = restLeft(live.rest)
                CampScene(left > 0, Modifier.fillMaxWidth().height(216.dp), wide = true)
                Put(elapsed(live.start), 20.dp, 62.dp, t(22, White))
                Box(Modifier.offset(4.dp, 26.dp).width(360.dp)) { Timer(live, form, left, actions) }
                Row(Modifier.fillMaxSize().padding(start = 12.dp, end = 12.dp, top = 204.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.weight(1f)) { Tall { Lifting(live, form, Modifier.fillMaxWidth(), bar = false); Spacer(Modifier.height(12.dp)) } }
                    Box(Modifier.weight(1f)) {
                        Tall {
                            if (form.plates != null) Box(Modifier.fillMaxWidth().padding(bottom = 12.dp).panel().padding(8.dp), contentAlignment = Alignment.Center) { Bar(form, Modifier) }
                            Others(live, form, Modifier.fillMaxWidth())
                            LiveEnd(Parts, live, form, actions)
                        }
                    }
                }
            } else if (oneColumn(state)) {
                Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Spacer(Modifier.fillMaxWidth().height(60.dp).background(DeepGrass))
                    Box(Modifier.width(560.dp)) { Page(12.dp) { GymRows(Parts, state, actions) } }
                }
            } else {
                CampScene(true, Modifier.fillMaxWidth().height(216.dp), wide = true)
                Put(state.today.gym.note, 20.dp, 64.dp, t(23, White))
                Row(Modifier.fillMaxSize().padding(top = 196.dp)) {
                    Box(Modifier.weight(1f)) { Page(12.dp) { GymRows(Parts, state, actions, second = false) } }
                    Box(Modifier.weight(1f)) { Page(12.dp) { GymRows(Parts, state, actions, first = false) } }
                }
            }
        }
    }

    @Composable
    override fun Pc(state: AppState, actions: Actions, onTab: (Tab) -> Unit) = Fonts {
        val today = state.today
        Box(Modifier.fillMaxSize().background(Grass)) {
            when (state.tab) {
                Tab.Home -> PcHome(state, actions) { onTab(Tab.Food) }
                Tab.Workout -> PcWorkout(state, actions)
                Tab.Food -> PcFood(state, actions)
                Tab.Sleep -> {
                    NightScene(Modifier.fillMaxWidth().height(224.dp))
                    Row(Modifier.fillMaxSize().padding(start = 12.dp, end = 12.dp, top = 212.dp, bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        LastNight(state, Modifier.weight(1f))
                        Nights(today.sleep, Modifier.weight(1f))
                    }
                }
                Tab.Settings -> Column {
                    Spacer(Modifier.fillMaxWidth().height(60.dp).background(DeepGrass))
                    Row(Modifier.weight(1f)) {
                        Box(Modifier.weight(0.82f)) { Page(12.dp) { SettingsRows(Parts, state, actions, second = false) } }
                        Box(Modifier.weight(1f)) { Page(12.dp) { SettingsRows(Parts, state, actions, first = false) } }
                    }
                }
            }
            val ink = if (state.tab == Tab.Home || state.tab == Tab.Food && atFoodDay(state)) Ink else White
            val title = when (state.tab) {
                Tab.Workout -> gymTitle(state)
                Tab.Food -> foodTitle(state)
                else -> "${today.weekday} ${today.dateText}"
            }
            Put(title, 20.dp, 38.dp, t(30, ink), room = 440.dp)
            Row(Modifier.align(Alignment.TopEnd).padding(top = 5.dp, end = 12.dp)) {
                Tab.entries.forEach { tab -> NavTab(tab, tab == state.tab, Modifier.width(100.dp), White, Ink, ink) { onTab(tab) } }
            }
        }
    }

    @Composable
    private fun PcHome(state: AppState, actions: Actions, toFood: () -> Unit) = BoxWithConstraints(Modifier.fillMaxSize()) {
        val today = state.today
        val density = LocalDensity.current
        val px = with(density) { 4.dp.toPx() }.roundToInt().coerceAtLeast(1)
        val cells = ceil(with(density) { maxWidth.toPx() } / px).toInt().coerceIn(100, 1000)
        val scene = remember(cells) { WeekScene(cells) }
        val unit = with(density) { px.toDp() }
        val index = today.week.indexOfFirst { it.isToday }.coerceAtLeast(0)
        val here = scene.flagAt(index) + 6

        Column(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxWidth().height(unit * WeekScene.HEIGHT).drawBehind {
                pixels(scene.picture, 0, 0, px)
                for (x in 0..minOf(here, cells - 1)) drawRect(Red, Offset((x * px).toFloat(), (scene.ground(x) * px).toFloat()), Size(px.toFloat(), 2f * px))
                today.week.forEachIndexed { i, day ->
                    val x = scene.flagAt(i)
                    if (!day.isToday) pixels(if ((day.percent ?: 0) >= 100) Art.flagDone else Art.flagAhead, x * px, (scene.ground(x) - 8) * px, px)
                }
                pixels(Art.hiker[0], (here - 6) * px, (scene.ground(here) - 17) * px, px)
            }) {
                Put(if (today.percent >= 100) "Today's summit reached" else "${today.percent}% of today climbed", 20.dp, 64.dp, t(23))
                today.week.forEachIndexed { i, day ->
                    val x = unit * (scene.flagAt(i) + 3)
                    val y = unit * (scene.ground(scene.flagAt(i)) + 4)
                    Box(Modifier.offset(x - 34.dp, y).size(68.dp, 50.dp).panel(DeepGrass, DeepGrass)) {
                        Put(day.label, 34.dp, 22.dp, t(24, White), Side.Mid)
                        Put(day.percent?.let { "$it%" } ?: "–", 34.dp, 42.dp, t(21, White), Side.Mid)
                    }
                }
            }
            Row(Modifier.fillMaxSize().padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f).fillMaxHeight().panel().padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.SpaceEvenly) {
                    WaterRow(today, actions, narrow = false)
                    Divide()
                    StepsRow(state)
                    if (today.supplements.isEmpty()) Divide() else today.supplements.take(1).forEach { Divide(); DoseRow(it, actions) }
                }
                PcPlate(today, Modifier.width(238.dp).fillMaxHeight(), toFood)
                Column(Modifier.weight(1f).fillMaxHeight()) {
                    Column(Modifier.fillMaxWidth().weight(1f).panel().padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.SpaceEvenly) {
                        SleepRow(state)
                        val rest = today.supplements.drop(1).take(3)
                        if (rest.isEmpty()) {
                            NightBars(today.sleep, 84.dp, PALETTE.getValue('2'), Red, Ink, t(20, Muted), barWidth = 0.5f, step = 4.dp)
                            BasicText(today.sleep.tip, style = t(21), maxLines = 1)
                        } else rest.forEach { Divide(); DoseRow(it, actions) }
                    }
                }
            }
        }
    }

    @Composable
    private fun PcPlate(today: Today, modifier: Modifier, open: () -> Unit) {
        val day = today.food.today
        Column(modifier.panel().press("Open food", onClick = open).padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Picture(Art.food, 3.dp)
                    BasicText("Food", Modifier.padding(start = 12.dp), t(26))
                }
                BasicText(if (day.empty) "–" else day.amount, style = t(48), maxLines = 1)
                BasicText(if (day.empty) "Nothing logged yet" else "of ${day.goal} kcal", style = t(22, Muted), maxLines = 1)
                Meter(day.fraction, Modifier.padding(top = 8.dp).fillMaxWidth().height(16.dp))
            }
            day.macros.forEach { macro ->
                Row { BasicText(macro.name, Modifier.weight(1f), t(22), maxLines = 1); BasicText(macro.text, style = t(22, Muted), maxLines = 1) }
            }
        }
    }

    // Watch

    @Composable
    override fun Scan(sheet: ScanSheet) = Fonts { ScanRows(Parts, sheet) }

    @Composable
    override fun WatchFood(today: Today, actions: Actions) = Fonts {
        Box(Modifier.size(260.dp).background(Color.Black)) { WatchFoodPage(Wrist, today.food, actions) }
    }

    @Composable
    override fun Watch(today: Today, actions: Actions) = Fonts {
        val water = today.water
        Box(Modifier.size(260.dp).background(Color.Black)) {
            Put(water.next?.let(Text::clock) ?: "done", 130.dp, 36.dp, t(24, White), Side.Mid)
            Flask(water.fraction, 9.dp, Modifier.offset(38.dp, 52.dp), dark = true)
            Put(water.amount, 154.dp, 108.dp, t(72, White), room = 88.dp)
            Put("of ${water.goal} L", 156.dp, 138.dp, t(26, NavOff))
            Push(water.add, Modifier.offset(46.dp, 164.dp).size(168.dp, 62.dp), 36, border = White, onClick = actions.drink)
        }
    }

    @Composable
    override fun WatchGym(today: Today, actions: Actions) = Fonts {
        Box(Modifier.size(260.dp).background(Color.Black)) { WatchGymPage(Wrist, today.gym, actions) }
    }

    private object Wrist : WatchKit {
        @Composable
        override fun Food(day: FoodDay) = Box(Modifier.fillMaxWidth().height(178.dp)) {
            Picture(Art.food, 4.dp, Modifier.offset(106.dp, 14.dp))
            Put(if (day.empty) "–" else day.amount, 130.dp, 106.dp, t(58, White), Side.Mid, 180.dp)
            Put("of ${day.goal} kcal", 130.dp, 128.dp, t(23, NavOff), Side.Mid)
            Meter(day.fraction, Modifier.offset(40.dp, 136.dp).size(180.dp, 12.dp))
            Put(day.protein.text + " protein", 130.dp, 168.dp, t(23, White), Side.Mid, 200.dp)
        }

        @Composable
        override fun Head(title: String, note: String) = Box(Modifier.fillMaxWidth().height(96.dp)) {
            Put(title, 130.dp, 56.dp, t(36, White), Side.Mid, 170.dp)
            Put(note, 130.dp, 80.dp, t(22, NavOff), Side.Mid, 206.dp)
        }

        @Composable
        override fun Choice(title: String, note: String, strong: Boolean, press: () -> Unit) = Box(
            Modifier.fillMaxWidth().padding(start = 26.dp, end = 26.dp, bottom = 6.dp).height(68.dp).panel(if (strong) Red else White, if (strong) White else NavOff).press(onClick = press),
        ) {
            Put(title, 104.dp, 31.dp, t(27, if (strong) White else Ink), Side.Mid, 184.dp)
            Put(note, 104.dp, 54.dp, t(22, if (strong) White else Muted), Side.Mid, 184.dp)
        }

        @Composable
        override fun Set(form: Form) {
            Put(form.lift?.lift?.name ?: "", 130.dp, 36.dp, t(26, White), Side.Mid, 156.dp)
            Put("${form.title} of ${form.lift?.sets?.size}" + if (form.beat.isEmpty()) "" else ", ${form.beat}", 130.dp, 59.dp, t(22, NavOff), Side.Mid, 200.dp)
            Number(Text.kg(form.kg), "kg", 66.dp, form.lessKg, form.moreKg)
            Number("${form.reps}", "reps", 120.dp, form.fewer, form.more)
            Push(if (form.editing) "Save" else "Set done", Modifier.offset(56.dp, 178.dp).size(148.dp, 54.dp), 30, border = White, onClick = form.save)
        }

        @Composable
        private fun Number(value: String, unit: String, y: Dp, less: () -> Unit, more: () -> Unit) {
            Hold("−", "Less $unit", White, Modifier.offset(20.dp, y).size(56.dp, 52.dp), less)
            Hold("+", "More $unit", White, Modifier.offset(184.dp, y).size(56.dp, 52.dp), more)
            Row(Modifier.offset(76.dp, y).size(108.dp, 52.dp), horizontalArrangement = Arrangement.Center) {
                BasicText(value, Modifier.alignByBaseline(), t(if (value.length > 4) 38 else 46, White), softWrap = false)
                BasicText(unit, Modifier.padding(start = 5.dp).alignByBaseline(), t(22, NavOff), softWrap = false)
            }
        }

        @Composable
        override fun Rest(rest: Rest, left: Long, form: Form, longer: () -> Unit, skip: () -> Unit) {
            Picture(Art.sit, 4.dp, Modifier.offset(78.dp, 14.dp))
            Picture(Art.fire[0], 4.dp, Modifier.offset(142.dp, 38.dp))
            Put(Text.timer(left, down = true), 130.dp, 136.dp, t(84, White), Side.Mid, 200.dp)
            Put("of ${total(rest)}", 130.dp, 156.dp, t(22, NavOff), Side.Mid)
            Put("then ${form.next}", 130.dp, 177.dp, t(22, NavOff), Side.Mid, 212.dp)
            Quiet("+15 s", Modifier.offset(50.dp, 184.dp).size(78.dp, 48.dp), 26, longer)
            Quiet("Skip", Modifier.offset(132.dp, 184.dp).size(78.dp, 48.dp), 26, skip)
        }
    }

    @Composable
    override fun WatchMore(today: Today, actions: Actions) = Fonts {
        Box(Modifier.size(260.dp).background(Color.Black)) {
            WatchPage({
                Put(today.steps.total?.let(Text::number) ?: "–", 140.dp, 84.dp, t(44, White), Side.End, 92.dp)
                Put("steps", 140.dp, 110.dp, t(24, NavOff), Side.End)
                Box(Modifier.offset(128.dp, 52.dp).size(4.dp, 60.dp).background(Red))
                Put(today.sleep.night?.let { Text.hours(it.asleepMin) } ?: "–", 142.dp, 84.dp, t(44, White), room = 92.dp)
                Put("asleep", 142.dp, 110.dp, t(24, NavOff))
            }) {
                today.supplements.forEach { dose ->
                    Box(
                        Modifier.fillMaxWidth().padding(start = 26.dp, end = 26.dp, bottom = 6.dp).height(68.dp).panel(White, if (dose.taken) White else NavOff)
                            .check(dose.taken, dose.name) { actions.toggle(dose.id) },
                    ) {
                        Picture(icon(dose), 4.dp, Modifier.offset(10.dp, 14.dp))
                        Put(dose.name, 66.dp, 31.dp, t(28), room = 104.dp)
                        Put(if (dose.taken) dose.note else "tap when taken", 66.dp, 54.dp, t(22, Muted), room = 134.dp)
                        if (dose.taken) Picture(Art.tick, 3.dp, Modifier.align(Alignment.TopEnd).padding(end = 10.dp, top = 12.dp))
                    }
                }
            }
        }
    }

    // PC reminder

    @Composable
    override fun Reminder(today: Today, drank: () -> Unit, later: () -> Unit) = Fonts {
        val water = today.water
        Box(Modifier.size(376.dp, 190.dp).drawBehind { box(Ink, Ink, 4.dp.toPx(), 6.dp.toPx(), 372.dp.toPx(), 184.dp.toPx()) }) {
            Box(Modifier.size(372.dp, 184.dp).panel()) {
                Box(Modifier.offset(16.dp, 16.dp).size(84.dp, 96.dp).panel(PALETTE.getValue('T'))) {
                    Box(Modifier.offset(4.dp, 76.dp).size(76.dp, 16.dp).background(PALETTE.getValue('g')))
                    Box(Modifier.offset(4.dp, 4.dp).size(76.dp, 88.dp).clipToBounds()) { Picture(Art.hiker[0], 5.dp, Modifier.offset(3.dp, 6.dp).size(70.dp, 82.dp)) }
                }
                Put("Time for ${water.glassMl} ml", 116.dp, 46.dp, t(31), room = 240.dp)
                Put("You have had ${water.amount} of ${water.goal} L.", 116.dp, 72.dp, t(22, Muted), room = 240.dp)
                Pips(water.glassesGoal, water.fraction, Modifier.offset(116.dp, 88.dp).size(240.dp, 14.dp))
                Push("Drank it", Modifier.offset(16.dp, 122.dp).size(212.dp, 50.dp), 28, onClick = drank)
                Quiet("In 15 min", Modifier.offset(236.dp, 122.dp).size(120.dp, 50.dp), onClick = later)
            }
        }
    }

    // Settings

    private object Parts : Kit {
        @Composable
        override fun Group(title: String, content: @Composable () -> Unit) =
            Column(Modifier.fillMaxWidth().padding(top = 8.dp).panel().padding(horizontal = 16.dp, vertical = 10.dp)) {
                BasicText(title, Modifier.padding(bottom = 4.dp), t(30))
                content()
            }

        @Composable
        override fun Stepper(label: String, value: String, less: () -> Unit, more: () -> Unit) =
            Row(Modifier.fillMaxWidth().heightIn(min = 54.dp), verticalAlignment = Alignment.CenterVertically) {
                BasicText(label, Modifier.weight(1f), t(24))
                Quiet("−", Modifier.size(48.dp).semantics { contentDescription = "Less: $label" }, 28, less)
                BasicText(value, Modifier.width(84.dp), t(28).copy(textAlign = TextAlign.Center), maxLines = 1)
                Quiet("+", Modifier.size(48.dp).semantics { contentDescription = "More: $label" }, 28, more)
            }

        @Composable
        override fun Switch(label: String, on: Boolean, set: (Boolean) -> Unit) =
            Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).check(on, label, set), verticalAlignment = Alignment.CenterVertically) {
                BasicText(label, Modifier.weight(1f), t(24))
                BasicText(if (on) "On" else "Off", Modifier.padding(end = 10.dp), t(22, Muted))
                Box(Modifier.size(36.dp).panel(), contentAlignment = Alignment.Center) { if (on) Picture(Art.tick, 2.5.dp) }
            }

        @Composable
        override fun Row(label: String, note: String, button: String?, open: (() -> Unit)?, press: () -> Unit) =
            Row(Modifier.fillMaxWidth().heightIn(min = 54.dp).padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).let { if (open != null) it.press(onClick = open) else it }.padding(end = 8.dp)) {
                    BasicText(label, style = t(24))
                    if (note.isNotEmpty()) BasicText(note, style = t(21, Muted))
                }
                if (button != null) Quiet(button, Modifier.size(104.dp, 48.dp), onClick = press)
            }

        @Composable
        override fun Input(hint: String, button: String, submit: (String) -> Unit) =
            TextInput(hint, t(24), Muted, Modifier.panel(), submit) { Quiet(button, Modifier.size(104.dp, 48.dp), onClick = it) }

        @Composable
        override fun Field(value: String, hint: String, set: (String) -> Unit) = TextLine(value, hint, t(26), Muted, Modifier.padding(top = 8.dp).panel(), set)

        @Composable
        override fun Button(text: String, strong: Boolean, modifier: Modifier, press: () -> Unit) =
            if (strong) Push(text, modifier.height(52.dp), 25, onClick = press) else Quiet(text, modifier.height(52.dp), 24, press)

        @Composable
        override fun Choice(options: List<String>, chosen: Int, pick: (Int) -> Unit) = Wrapped {
            options.forEachIndexed { i, text ->
                val on = i == chosen
                Box(Modifier.height(48.dp).option(on) { pick(i) }.panel(if (on) Ink else White).padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
                    BasicText(text, style = t(23, if (on) White else Ink), maxLines = 1)
                }
            }
        }

        @Composable
        override fun Line(label: String, unit: String, value: String, set: (String) -> Unit) =
            Row(Modifier.fillMaxWidth().heightIn(min = 54.dp), verticalAlignment = Alignment.CenterVertically) {
                BasicText(label, Modifier.weight(1f).padding(end = 8.dp), t(24))
                Box(Modifier.size(96.dp, 48.dp).panel().padding(horizontal = 10.dp), contentAlignment = Alignment.CenterEnd) {
                    NumberInput(value, label, t(28).copy(textAlign = TextAlign.End), Modifier.fillMaxWidth(), set)
                }
                BasicText(unit, Modifier.width(44.dp).padding(start = 8.dp), t(21, Muted), maxLines = 1)
            }

        @Composable
        override fun Amount(value: Double, unit: String, less: () -> Unit, more: () -> Unit, set: (Double) -> Unit) =
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp).height(64.dp).panel(), verticalAlignment = Alignment.CenterVertically) {
                Hold("−", "Less", Ink, Modifier.width(64.dp).fillMaxHeight(), less)
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.Center) {
                    Box(Modifier.alignByBaseline()) { NumberField(value, "Amount", t(46), Modifier.width(IntrinsicSize.Min), set) }
                    BasicText(unit, Modifier.padding(start = 8.dp).alignByBaseline(), t(23, Muted), softWrap = false, maxLines = 1)
                }
                Hold("+", "More", Ink, Modifier.width(64.dp).fillMaxHeight(), more)
            }

        @Composable
        override fun Facts(of: Macros) = Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
            listOf("kcal" to of.kcal, "protein" to of.protein, "carbs" to of.carbs, "fat" to of.fat).forEachIndexed { i, (name, value) ->
                Column(Modifier.weight(1f)) {
                    BasicText(Text.number(value.roundToInt()) + if (i > 0) " g" else "", style = t(30), maxLines = 1)
                    BasicText(name, style = t(20, Muted), maxLines = 1)
                }
            }
        }

        @Composable
        override fun Week(gym: GymState) {
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                gym.days.forEachIndexed { i, trained ->
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Picture(if (trained) Art.flagDone else Art.flagGrey, 4.dp)
                        BasicText(DAYS[i], Modifier.padding(top = 4.dp), t(21, if (trained) Ink else Muted), maxLines = 1)
                    }
                }
            }
            BasicText(gym.line, style = t(21, Muted))
        }

        @Composable
        override fun Note(text: String) = BasicText(text, Modifier.padding(top = 6.dp), t(21, Muted))

        @Composable
        override fun Looks(state: AppState, pick: (Look) -> Unit) =
            LookList(state, pick, t(28), t(21, Muted)) { on, content -> Box(Modifier.panel(White, if (on) Red else Ink).padding(4.dp)) { content() } }
    }
}
