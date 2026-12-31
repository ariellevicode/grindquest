package app.grindquest.ui

import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.grindquest.core.FoodDay
import app.grindquest.core.GymState
import app.grindquest.core.LiveState
import app.grindquest.core.Look
import app.grindquest.core.Macros
import app.grindquest.core.Rest
import app.grindquest.core.SetState
import app.grindquest.core.SleepState
import app.grindquest.core.SupplementState
import app.grindquest.core.Text
import app.grindquest.core.Today
import kotlin.math.roundToInt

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
    override val darkBottom = false
    override fun darkTop(tab: Tab, page: String) = false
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
                    Tab.Workout -> gymTitle(state)
                    Tab.Food -> foodTitle(state)
                    Tab.Sleep -> "Sleep"
                    Tab.Settings -> if (today.needsSetup) "Set your goals" else "Settings"
                }
                val live = today.gym.live
                Put(title, 16.dp, 40.dp, big(30), room = 220.dp)
                Put(if (state.tab == Tab.Food) Text.date(foodDay(state).date) else if (state.tab != Tab.Workout) today.dateText else if (live == null) today.gym.note else elapsed(live.start), 16.dp, 40.dp, small(22, Muted), Side.End)
                Box(Modifier.fillMaxWidth().height(rule).align(Alignment.BottomCenter).background(Ink))
            }
            Box(Modifier.weight(1f)) {
                when (state.tab) {
                    Tab.Home -> Home(state, actions) { onTab(Tab.Food) }
                    Tab.Workout -> {
                        val live = today.gym.live
                        if (live != null && training(state)) {
                            val form = rememberForm(live, actions)
                            Lifting(live, form, { Timer(live, form, actions) }) {
                                Others(live, form)
                                Box(Modifier.padding(16.dp)) { LiveEnd(Parts, live, form, actions) }
                            }
                        } else Page(16.dp) { GymRows(Parts, state, actions) }
                    }
                    Tab.Food -> if (atFoodDay(state)) Tall { Food(FoodNav(state, actions)) } else Page(16.dp) { FoodRows(Parts, state, actions) }
                    Tab.Sleep -> Tall { SleepView(state) }
                    Tab.Settings -> Page(16.dp) { SettingsRows(Parts, state, actions) }
                }
            }
            if (bars.typing) Spacer(Modifier.height(bars.bottom))
            else Row(Modifier.fillMaxWidth().background(White).drawBehind { drawRect(Ink, size = Size(size.width, rule.toPx())) }) {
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
        Tab.Workout -> "Workout"
        Tab.Food -> "Food"
        Tab.Sleep -> "Sleep"
        Tab.Settings -> "Settings"
    }

    @Composable
    private fun Home(state: AppState, actions: Actions, toFood: () -> Unit) = Tall { room ->
        val today = state.today
        val extra = (56 * today.supplements.size).dp
        val free = maxOf(room - extra, 560.dp)
        val tall = free * 0.4f
        val rest = (free - tall) / 3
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
        val number = minOf(rest.value * 0.66f, 104f)
        val at = rest - 45.dp
        val food = today.food.today
        Strip(Modifier.fillMaxWidth().height(rest).press("Open food", onClick = toFood), food.fraction, food.total.kcal >= food.goals.kcal) { ink ->
            Put(if (food.empty) "–" else food.amount, 14.dp, at, big(number, ink), room = 190.dp)
            if (!food.empty) {
                Put("Protein  ${food.protein.grams} g", 216.dp, at - 26.dp, big(20, ink), room = 130.dp)
                Put(food.protein.note, 216.dp, at - 2.dp, small(19, ink), room = 130.dp)
            }
            Put("Food", 16.dp, rest - 14.dp, big(22, ink))
            Put(if (food.empty) "Nothing eaten yet" else "of ${food.goal} kcal", 16.dp, rest - 14.dp, small(19, ink), Side.End, 260.dp)
        }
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

    // Workout

    /** The exercise as a table, with the button that logs a set always in reach under it. */
    @Composable
    private fun Lifting(live: LiveState, form: Form, above: @Composable () -> Unit, below: @Composable () -> Unit) = Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f)) {
            Tall {
                above()
                Table(live, form)
                below()
            }
        }
        if (form.set != null) Row(Modifier.fillMaxWidth().background(White).padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (form.editing) Block("Take back", Modifier.weight(1f).height(60.dp).border(rule, Ink), 24, White, Ink, form.undo)
            Block(if (form.editing) "Save set ${form.set.number}" else "Finish set ${form.set.number}", Modifier.weight(1f).height(60.dp), 28, onClick = form.save)
        }
    }

    /** Orange runs out with the rest. Between rests it shows how far the workout is. */
    @Composable
    private fun Timer(live: LiveState, form: Form, actions: Actions) {
        val left = restLeft(live.rest)
        val resting = left > 0
        val share = if (resting) fraction(live.rest, left) else if (live.allSets == 0) 0f else live.doneSets / live.allSets.toFloat()
        Box(Modifier.fillMaxWidth().height(166.dp).drawBehind {
            drawRect(Hot, size = Size(size.width * share, size.height))
            drawRect(Ink, Offset(0f, size.height - rule.toPx()), Size(size.width, rule.toPx()))
        }) {
            Put(if (resting) Text.timer(left, down = true) else form.title, 10.dp, 120.dp, big(140, tight = -2.0), room = if (resting) 236.dp else 330.dp)
            if (resting) {
                Put("Rest", 16.dp, 150.dp, big(24))
                Put("of ${total(live.rest)}", 72.dp, 150.dp, small(19))
                Column(Modifier.align(Alignment.TopEnd).padding(end = 16.dp, top = 6.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Block("+15 s", Modifier.size(80.dp, 48.dp)) { actions.gym { moveRest(15) } }
                    Block("−15 s", Modifier.size(80.dp, 48.dp)) { actions.gym { moveRest(-15) } }
                    Block("Skip", Modifier.size(80.dp, 48.dp)) { actions.gym { skipRest() } }
                }
            } else Put("${live.doneSets} of ${live.allSets} sets done", 16.dp, 150.dp, big(24))
        }
    }

    @Composable
    private fun Table(live: LiveState, form: Form) {
        val lift = form.lift
        if (lift == null) {
            BasicText(if (live.lifts.isEmpty()) "Add an exercise to begin" else "Every set is done", Modifier.padding(horizontal = 16.dp, vertical = 14.dp), big(36))
            return
        }
        Box(Modifier.fillMaxWidth().height(78.dp)) {
            Put(lift.lift.name, 16.dp, 42.dp, big(36), room = if (form.plates == null) 328.dp else 200.dp)
            form.plates?.let { Put(it, 16.dp, 41.dp, small(19, Muted), Side.End, 126.dp) }
            Put("Set", 16.dp, 68.dp, small(18, Muted))
            Put("Last time", 52.dp, 68.dp, small(18, Muted))
            Put("kg", 134.dp, 68.dp, small(18, Muted), Side.End)
            Put("reps", 70.dp, 68.dp, small(18, Muted), Side.End)
        }
        lift.sets.forEach { set ->
            if (set.number == form.set?.number) Current(form)
            else {
                val ink = if (set.done) White else Muted
                Box(
                    Modifier.fillMaxWidth().height(52.dp).background(if (set.done) Ink else White)
                        .drawBehind { drawRect(if (set.done) Color(0xFF444444) else Color(0xFFD0D0D0), Offset(0f, size.height - 1.5.dp.toPx()), Size(size.width, 1.5.dp.toPx())) }
                        .let { if (set.done) it.press("Change set ${set.number}") { form.pick(lift.lift.id, set.number) } else it },
                ) {
                    Put("${set.number}", 16.dp, 34.dp, big(24, if (set.done) White else Ink))
                    set.last?.let { Put(it.text, 52.dp, 34.dp, small(20, ink)) }
                    Put(Text.kg(set.kg), 134.dp, 36.dp, big(30, ink), Side.End)
                    Put("${set.reps}", 70.dp, 36.dp, big(30, ink), Side.End)
                    if (set.done) Box(Modifier.align(Alignment.CenterEnd).padding(end = 18.dp).size(22.dp).drawBehind { with(Tick) { draw(0f, 0f, size.width, White, 3f, StrokeCap.Butt) } })
                    else Box(Modifier.align(Alignment.CenterEnd).padding(end = 16.dp).size(26.dp).border(2.5.dp, Outline))
                }
            }
        }
    }

    @Composable
    private fun Current(form: Form) = Column(Modifier.fillMaxWidth().background(Hot)) {
        Box(Modifier.fillMaxWidth().height(80.dp)) {
            Put("${form.set?.number}", 16.dp, 50.dp, big(26))
            form.set?.last?.let { Put(it.text, 52.dp, 50.dp, small(20)) }
            val kg = Text.kg(form.kg)
            Row(Modifier.align(Alignment.CenterEnd).padding(end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Cell(Modifier.width(96.dp)) { NumberField(form.kg, "Weight in kg", big(if (kg.length > 4) 38 else 46).copy(textAlign = TextAlign.End), Modifier.fillMaxWidth(), form.setKg) }
                Spacer(Modifier.width(6.dp))
                Cell(Modifier.width(58.dp)) { NumberField(form.reps.toDouble(), "Reps", big(46).copy(textAlign = TextAlign.End), Modifier.fillMaxWidth()) { form.setReps(it.toInt()) } }
                Box(Modifier.padding(start = 14.dp).size(28.dp).background(White).border(2.5.dp, Ink).press("Finish the set", onClick = form.save))
            }
        }
        val step = Text.kg(form.lift?.lift?.gear?.stepKg ?: 2.5)
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Hold("−$step kg", "Less kg", Modifier.weight(1f), form.lessKg)
            Hold("+$step kg", "More kg", Modifier.weight(1f), form.moreKg)
            Hold("−1 rep", "Less reps", Modifier.weight(1f), form.fewer)
            Hold("+1 rep", "More reps", Modifier.weight(1f), form.more)
        }
    }

    @Composable
    private fun Cell(modifier: Modifier, content: @Composable () -> Unit) =
        Box(modifier.height(58.dp).background(White).padding(horizontal = 8.dp), contentAlignment = Alignment.CenterEnd) { content() }

    @Composable
    private fun Hold(text: String, label: String, modifier: Modifier, step: () -> Unit) {
        val (source, pressed, click) = rememberHold(step)
        Box(modifier.height(48.dp).background(if (pressed) Muted else Ink).pressable(source, click).semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
            BasicText(text, style = big(20, White), softWrap = false)
        }
    }

    @Composable
    private fun Others(live: LiveState, form: Form) = Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        val others = live.lifts.filter { it.lift.id != form.lift?.lift?.id }
        if (others.isNotEmpty()) BasicText("Next", Modifier.padding(top = 18.dp), small(19, Muted))
        others.forEach { lift ->
            Box(Modifier.fillMaxWidth().height(44.dp).press("Do ${lift.lift.name}") { form.pick(lift.lift.id, 0) }) {
                Put(lift.lift.name, 0.dp, 29.dp, big(24, if (lift.done) Muted else Ink), room = 190.dp)
                Put(lift.note, 0.dp, 29.dp, small(20, Muted), Side.End, 132.dp)
            }
        }
    }

    // Food

    @Composable
    private fun Food(nav: FoodNav) {
        Turns(nav)
        Totals(nav.day)
        Meals(nav)
        Spacer(Modifier.height(16.dp))
    }

    @Composable
    private fun Turns(nav: FoodNav) = Row(
        Modifier.fillMaxWidth().height(60.dp).drawBehind { drawRect(Ink, Offset(0f, size.height - rule.toPx()), Size(size.width, rule.toPx())) }.padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Turn("‹", "The day before", nav.earlier)
        BasicText(nav.day.label, Modifier.weight(1f), big(26).copy(textAlign = TextAlign.Center), maxLines = 1)
        Turn("›", "The day after", nav.later)
    }

    @Composable
    private fun Turn(sign: String, label: String, go: (() -> Unit)?) =
        if (go == null) Spacer(Modifier.size(48.dp)) else Block(sign, Modifier.size(48.dp).semantics { contentDescription = label }, 30, onClick = go)

    /** Energy as the big strip, and the three it is made of under it. */
    @Composable
    private fun Totals(day: FoodDay) {
        Strip(Modifier.fillMaxWidth().height(172.dp), day.fraction, day.total.kcal >= day.goals.kcal) { ink ->
            Put(if (day.empty) "–" else day.amount, 10.dp, 116.dp, big(134, ink, -2.0), room = 236.dp)
            Put("kcal", 16.dp, 154.dp, big(24, ink))
            Put(if (day.empty) "Nothing logged yet" else day.note, 16.dp, 154.dp, big(24, ink), Side.End, 220.dp)
            Put("of ${day.goal}", 16.dp, 40.dp, small(21, ink), Side.End)
        }
        day.macros.forEach { macro ->
            Strip(Modifier.fillMaxWidth().height(58.dp), macro.fraction, macro.done) { ink ->
                Put(macro.name, 16.dp, 38.dp, big(24, ink))
                Put("${macro.grams} g", 112.dp, 39.dp, big(30, ink), room = 80.dp)
                Put(if (day.empty) "of ${macro.goal} g" else macro.note, 16.dp, 37.dp, small(20, ink), Side.End, 140.dp)
            }
        }
    }

    @Composable
    private fun Meals(nav: FoodNav) = nav.day.slots.forEach { meal ->
        Row(
            Modifier.fillMaxWidth().padding(top = 8.dp).height(56.dp).drawBehind { drawRect(Ink, Offset(0f, size.height - rule.toPx()), Size(size.width, rule.toPx())) }.padding(start = 16.dp, end = 16.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText(meal.slot.title, Modifier.weight(1f), big(28), maxLines = 1)
            if (meal.eaten.isNotEmpty()) BasicText("${Text.number(meal.kcal)} kcal", Modifier.padding(end = 14.dp), big(22), maxLines = 1)
            Block("Add", Modifier.size(76.dp, 48.dp).semantics { contentDescription = "Add to ${meal.slot.title.lowercase()}" }, 22) { nav.add(meal.slot) }
        }
        meal.eaten.forEach { item ->
            Row(
                Modifier.fillMaxWidth().heightIn(min = 52.dp).press("Change it") { nav.change(item) }
                    .drawBehind { drawRect(Color(0xFFD0D0D0), Offset(16.dp.toPx(), size.height - 1.5.dp.toPx()), Size(size.width - 32.dp.toPx(), 1.5.dp.toPx())) }
                    .padding(horizontal = 16.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f).padding(end = 12.dp)) {
                    BasicText(item.what.food.name, style = big(22), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    BasicText(item.what.amount, style = small(18, Muted), maxLines = 1)
                }
                BasicText(Text.number(item.what.kcal), style = big(28), maxLines = 1)
            }
        }
    }

    // PC

    @Composable
    private fun PcFood(state: AppState, actions: Actions) {
        if (atFoodDay(state)) Row(Modifier.fillMaxSize()) {
            val nav = FoodNav(state, actions)
            Column(Modifier.weight(1f)) { Turns(nav); Totals(nav.day) }
            Box(Modifier.width(rule).fillMaxHeight().background(Ink))
            Box(Modifier.weight(1f)) { Tall { Meals(nav); Spacer(Modifier.height(16.dp)) } }
        } else Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) { Box(Modifier.width(560.dp)) { Page(20.dp) { FoodRows(Parts, state, actions) } } }
    }

    @Composable
    private fun PcWorkout(state: AppState, actions: Actions) {
        val live = state.today.gym.live
        if (live != null && training(state)) Row(Modifier.fillMaxSize()) {
            val form = rememberForm(live, actions)
            Box(Modifier.weight(1.1f)) { Lifting(live, form, {}) {} }
            Box(Modifier.width(rule).fillMaxHeight().background(Ink))
            Box(Modifier.weight(1f)) {
                Tall {
                    Timer(live, form, actions)
                    Others(live, form)
                    Box(Modifier.padding(16.dp)) { LiveEnd(Parts, live, form, actions) }
                }
            }
        }
        else if (oneColumn(state)) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) { Box(Modifier.width(560.dp)) { Page(20.dp) { GymRows(Parts, state, actions) } } }
        else Row(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f)) { Page(20.dp) { GymRows(Parts, state, actions, second = false) } }
            Box(Modifier.width(rule).fillMaxHeight().background(Ink))
            Box(Modifier.weight(1f)) { Page(20.dp) { GymRows(Parts, state, actions, first = false) } }
        }
    }

    @Composable
    override fun Pc(state: AppState, actions: Actions, onTab: (Tab) -> Unit) = Fonts {
        val today = state.today
        Column(Modifier.fillMaxSize().background(White)) {
            Box(Modifier.fillMaxWidth().height(64.dp)) {
                val live = today.gym.live
                val title = when (state.tab) {
                    Tab.Workout -> gymTitle(state) + if (live == null) "" else ", ${elapsed(live.start)}"
                    Tab.Food -> foodTitle(state)
                    else -> "${today.weekday} ${today.dateText}"
                }
                Put(title, 20.dp, 42.dp, big(30), room = 450.dp)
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
                Tab.Home -> PcHome(state, actions) { onTab(Tab.Food) }
                Tab.Workout -> PcWorkout(state, actions)
                Tab.Food -> PcFood(state, actions)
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
    private fun PcHome(state: AppState, actions: Actions, toFood: () -> Unit) {
        val today = state.today
        val water = today.water
        Row(Modifier.fillMaxWidth().fillMaxHeight((556 - 64 - 98) / (556 - 64).toFloat())) {
            Strip(Modifier.weight(1.15f).fillMaxHeight(), water.fraction, water.done, upright = true) { ink ->
                Put("Water", 14.dp, 32.dp, big(26, ink))
                Put("of ${water.goal} litres", 16.dp, 32.dp, small(21, ink), Side.End)
                Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(392.dp)) {
                    Put(water.amount, 10.dp, 250.dp, big(230, ink, -4.0), room = 270.dp)
                    Put("${water.glasses} of ${water.glassesGoal} glasses, ${water.note}", 16.dp, 290.dp, small(20, ink), room = 190.dp)
                    if (water.canUndo) Undo(Modifier.align(Alignment.TopEnd).offset(y = 260.dp).size(64.dp, 48.dp), ink, 20, actions.undo)
                    Block(
                        water.add, Modifier.fillMaxWidth().padding(start = 16.dp, end = 18.dp).offset(y = 318.dp).height(58.dp),
                        28, if (water.done) White else Ink, if (water.done) Ink else White, actions.drink,
                    )
                }
            }
            val food = today.food.today
            Strip(Modifier.weight(1.1f).fillMaxHeight().press("Open food", onClick = toFood), food.fraction, food.total.kcal >= food.goals.kcal, upright = true) { ink ->
                Put("Food", 14.dp, 32.dp, big(26, ink))
                Put("of ${food.goal} kcal", 16.dp, 32.dp, small(21, ink), Side.End)
                Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(392.dp)) {
                    Put(if (food.empty) "–" else food.amount, 12.dp, 250.dp, big(140, ink, -1.0), room = 240.dp)
                    Put(if (food.empty) "Nothing logged yet" else food.note, 16.dp, 290.dp, small(20, ink), room = 220.dp)
                    if (!food.empty) food.macros.forEachIndexed { i, macro -> Put("${macro.name} ${macro.text}", 16.dp, (326 + 26 * i).dp, big(20, ink), room = 220.dp) }
                }
            }
            Strip(Modifier.weight(1f).fillMaxHeight(), today.steps.fraction, today.steps.done, upright = true) { ink ->
                Put("Steps", 14.dp, 32.dp, big(26, ink))
                Put("of ${Text.number(today.steps.goal)}", 16.dp, 32.dp, small(21, ink), Side.End)
                Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(392.dp)) {
                    Put(today.steps.total?.let(Text::number) ?: "–", 12.dp, 250.dp, big(140, ink, -1.0), room = 212.dp)
                    Put(if (today.steps.total == null) state.stepsHint else today.steps.note, 16.dp, 290.dp, small(20, ink), room = 206.dp)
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
                Put(night?.let { Text.hours(it.asleepMin) } ?: "–", 12.dp, 250.dp, big(if (full) 150 else 190, ink, -1.0), room = if (full) 212.dp else 330.dp)
                Put(if (night == null) state.sleepHint else sleep.note, 16.dp, 290.dp, small(20, ink), room = if (full) 206.dp else 280.dp)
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
            Halves(fill) { WatchWords(today, it) }
        }
    }

    @Composable
    private fun Halves(fill: Float, words: @Composable (Color) -> Unit) {
        Box(Modifier.drawWithContent { clipRect(bottom = size.height * (1 - fill)) { this@drawWithContent.drawContent() } }) { words(White) }
        Box(Modifier.drawWithContent { clipRect(top = size.height * (1 - fill)) { this@drawWithContent.drawContent() } }) { words(Ink) }
    }

    @Composable
    private fun WatchWords(today: Today, color: Color) =
        Box(Modifier.size(260.dp).clearAndSetSemantics { }) {
            Put(today.water.next?.let(Text::clock) ?: "done", 130.dp, 46.dp, big(24, color), Side.Mid)
            Put(today.water.amount, 130.dp, 166.dp, big(132, color, -3.0), Side.Mid, 210.dp)
            Put(today.water.add, 130.dp, 207.dp, big(34, color), Side.Mid)
            Put("of ${today.water.goal} litres", 130.dp, 234.dp, small(21, color), Side.Mid)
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
        override fun Food(day: FoodDay) = Column {
            Box(Modifier.size(260.dp, 140.dp).drawBehind { drawRect(Hot, size = Size(size.width * day.fraction, size.height)) }) {
                // Black where the orange is, white where it isn't yet
                Box(Modifier.drawWithContent { clipRect(left = 260.dp.toPx() * day.fraction, right = 260.dp.toPx()) { this@drawWithContent.drawContent() } }) { Kcal(day, White) }
                Box(Modifier.clearAndSetSemantics { }.drawWithContent { clipRect(right = 260.dp.toPx() * day.fraction) { this@drawWithContent.drawContent() } }) { Kcal(day, Ink) }
            }
            Box(Modifier.fillMaxWidth().height(46.dp)) { Put("Protein ${day.protein.text}", 130.dp, 30.dp, big(26, White), Side.Mid, 210.dp) }
        }

        @Composable
        private fun Kcal(day: FoodDay, ink: Color) = Box(Modifier.size(260.dp, 140.dp)) {
            Put("Food", 130.dp, 38.dp, big(24, ink), Side.Mid)
            Put(if (day.empty) "–" else day.amount, 130.dp, 104.dp, big(80, ink, -1.0), Side.Mid, 200.dp)
            Put("of ${day.goal} kcal", 130.dp, 129.dp, small(21, ink), Side.Mid)
        }

        @Composable
        override fun Head(title: String, note: String) = Box(Modifier.fillMaxWidth().height(100.dp)) {
            Put(title, 130.dp, 60.dp, big(38, White), Side.Mid, 180.dp)
            Put(note, 130.dp, 86.dp, small(22, White), Side.Mid, 210.dp)
        }

        @Composable
        override fun Choice(title: String, note: String, strong: Boolean, press: () -> Unit) =
            Box(Modifier.fillMaxWidth().padding(bottom = 4.dp).height(64.dp).background(if (strong) Hot else White).press(onClick = press)) {
                Put(title, 130.dp, 30.dp, big(28), Side.Mid, 206.dp)
                Put(note, 130.dp, 53.dp, small(21), Side.Mid, 200.dp)
            }

        @Composable
        override fun Set(form: Form) {
            Put(form.lift?.lift?.name ?: "", 130.dp, 34.dp, big(26, White), Side.Mid, 150.dp)
            Put("${form.title} of ${form.lift?.sets?.size}" + if (form.beat.isEmpty()) "" else ", ${form.beat}", 130.dp, 57.dp, small(21, White), Side.Mid, 200.dp)
            Number(Text.kg(form.kg), "kg", 66.dp, form.lessKg, form.moreKg)
            Number("${form.reps}", "reps", 122.dp, form.fewer, form.more)
            Box(Modifier.offset(0.dp, 182.dp).size(260.dp, 78.dp).background(Hot).press(onClick = form.save)) {
                Put(if (form.editing) "Save set ${form.set?.number}" else "Finish set ${form.set?.number}", 130.dp, 40.dp, big(32), Side.Mid)
            }
        }

        @Composable
        private fun Number(value: String, unit: String, y: Dp, less: () -> Unit, more: () -> Unit) {
            Side("−", "Less $unit", Modifier.offset(18.dp, y).size(58.dp, 52.dp), less)
            Side("+", "More $unit", Modifier.offset(184.dp, y).size(58.dp, 52.dp), more)
            Row(Modifier.offset(76.dp, y).size(108.dp, 52.dp).background(White), horizontalArrangement = Arrangement.Center) {
                BasicText(value, Modifier.alignByBaseline(), big(if (value.length > 4) 38 else 44), softWrap = false)
                BasicText(unit, Modifier.padding(start = 5.dp).alignByBaseline(), small(21), softWrap = false)
            }
        }

        @Composable
        private fun Side(sign: String, label: String, modifier: Modifier, step: () -> Unit) {
            val (source, pressed, click) = rememberHold(step)
            Box(modifier.background(if (pressed) Muted else Color.Black).pressable(source, click).semantics { contentDescription = label }, contentAlignment = Alignment.Center) { BasicText(sign, style = big(40, White)) }
        }

        @Composable
        override fun Rest(rest: Rest, left: Long, form: Form, longer: () -> Unit, skip: () -> Unit) {
            val fill = fraction(rest, left)
            Box(Modifier.size(260.dp).drawBehind { drawRect(Hot, Offset(0f, size.height * (1 - fill)), Size(size.width, size.height * fill)) }) {
                Halves(fill) { color ->
                    Box(Modifier.size(260.dp)) {
                        Put("Rest", 130.dp, 44.dp, big(26, color), Side.Mid)
                        Put(Text.timer(left, down = true), 130.dp, 138.dp, big(120, color, -2.0), Side.Mid, 220.dp)
                        Put(form.next, 130.dp, 166.dp, small(21, color), Side.Mid, 220.dp)
                    }
                }
                Block("+15 s", Modifier.offset(48.dp, 180.dp).size(80.dp, 50.dp), 24, White, Ink, longer)
                Block("Skip", Modifier.offset(132.dp, 180.dp).size(80.dp, 50.dp), 24, White, Ink, skip)
            }
        }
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
        override fun Row(label: String, note: String, button: String?, open: (() -> Unit)?, press: () -> Unit) =
            Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).line().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).let { if (open != null) it.press(onClick = open) else it }.padding(end = 8.dp)) {
                    BasicText(label, style = big(22))
                    if (note.isNotEmpty()) BasicText(note, style = small(19, Muted))
                }
                if (button != null) Block(button, Modifier.height(48.dp).widthIn(min = 96.dp), 22, onClick = press)
            }

        @Composable
        override fun Input(hint: String, button: String, submit: (String) -> Unit) =
            TextInput(hint, big(22), Muted, Modifier.border(2.dp, Ink), submit) { Block(button, Modifier.size(96.dp, 48.dp), 22, onClick = it) }

        @Composable
        override fun Field(value: String, hint: String, set: (String) -> Unit) = Box(Modifier.padding(top = 10.dp)) { TextLine(value, hint, big(24), Muted, Modifier.border(2.dp, Ink), set) }

        @Composable
        override fun Button(text: String, strong: Boolean, modifier: Modifier, press: () -> Unit) =
            if (strong) Block(text, modifier.height(52.dp), 22, onClick = press) else Block(text, modifier.height(52.dp).border(rule, Ink), 22, White, Ink, press)

        @Composable
        override fun Choice(options: List<String>, chosen: Int, pick: (Int) -> Unit) = Wrapped {
            options.forEachIndexed { i, text ->
                val on = i == chosen
                Box(Modifier.height(48.dp).option(on) { pick(i) }.background(if (on) Ink else White).border(rule, Ink).padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
                    BasicText(text, style = big(21, if (on) White else Ink), maxLines = 1)
                }
            }
        }

        @Composable
        override fun Line(label: String, unit: String, value: String, set: (String) -> Unit) =
            Row(Modifier.fillMaxWidth().heightIn(min = 58.dp).line(), verticalAlignment = Alignment.CenterVertically) {
                BasicText(label, Modifier.weight(1f).padding(end = 8.dp), big(22))
                Box(Modifier.size(96.dp, 48.dp).border(rule, Ink).padding(horizontal = 10.dp), contentAlignment = Alignment.CenterEnd) {
                    NumberInput(value, label, big(28).copy(textAlign = TextAlign.End), Modifier.fillMaxWidth(), set)
                }
                BasicText(unit, Modifier.width(44.dp).padding(start = 8.dp), small(19, Muted), maxLines = 1)
            }

        @Composable
        override fun Amount(value: Double, unit: String, less: () -> Unit, more: () -> Unit, set: (Double) -> Unit) =
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp).height(76.dp).background(Hot).padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Hold("−", "Less", Modifier.width(60.dp).fillMaxHeight(), less)
                Row(Modifier.weight(1f).padding(horizontal = 8.dp).fillMaxHeight().background(White), horizontalArrangement = Arrangement.Center) {
                    Box(Modifier.alignByBaseline()) { NumberField(value, "Amount", big(50), Modifier.width(IntrinsicSize.Min), set) }
                    BasicText(unit, Modifier.padding(start = 8.dp).alignByBaseline(), small(21, Muted), softWrap = false, maxLines = 1)
                }
                Hold("+", "More", Modifier.width(60.dp).fillMaxHeight(), more)
            }

        @Composable
        override fun Facts(of: Macros) = Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
            listOf("kcal" to of.kcal, "protein" to of.protein, "carbs" to of.carbs, "fat" to of.fat).forEachIndexed { i, (name, value) ->
                Column(Modifier.weight(1f)) {
                    BasicText(Text.number(value.roundToInt()) + if (i > 0) " g" else "", style = big(32), maxLines = 1)
                    BasicText(name, style = small(19, Muted), maxLines = 1)
                }
            }
        }

        @Composable
        override fun Week(gym: GymState) {
            Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                gym.days.forEachIndexed { i, trained ->
                    Box(Modifier.weight(1f).height(52.dp).background(if (trained) Ink else White).border(rule, if (trained) Ink else Outline), contentAlignment = Alignment.Center) {
                        BasicText(DAYS[i], style = big(20, if (trained) White else Ink), maxLines = 1, softWrap = false)
                    }
                }
            }
            BasicText(gym.line, style = small(19, Muted))
        }

        @Composable
        override fun Note(text: String) = BasicText(text, Modifier.padding(top = 10.dp), small(19, Muted))

        @Composable
        override fun Looks(state: AppState, pick: (Look) -> Unit) =
            LookList(state, pick, big(28), small(19, Muted)) { on, content ->
                Box(Modifier.border(if (on) 4.dp else 2.dp, Ink).padding(if (on) 4.dp else 2.dp)) { content() }
            }
    }
}
