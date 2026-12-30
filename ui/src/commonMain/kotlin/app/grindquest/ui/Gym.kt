package app.grindquest.ui

import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import app.grindquest.core.FoodDay
import app.grindquest.core.Gear
import app.grindquest.core.GymState
import app.grindquest.core.Lift
import app.grindquest.core.LiftState
import app.grindquest.core.Lifts
import app.grindquest.core.LiveState
import app.grindquest.core.Plan
import app.grindquest.core.Rest
import app.grindquest.core.Routine
import app.grindquest.core.RoutineState
import app.grindquest.core.SetState
import app.grindquest.core.Text
import app.grindquest.core.systemClock
import kotlinx.coroutines.delay

/** What a running timer reads. A picture of a screen can stop it. */
val LocalClock = staticCompositionLocalOf { systemClock }

/** The pages inside the workout tab. The app keeps where it is, so Back works everywhere. */
object GymPage {
    const val HOME = ""
    /** Adding to the workout going on, and not to a routine. */
    const val ADD = "pick/"
    fun edit(id: String) = "edit/$id"
    fun pick(id: String) = "pick/$id"
    fun past(id: String) = "past/$id"

    fun back(page: String): String = if (page.startsWith("pick/") && page != ADD) edit(page.substringAfter('/')) else HOME
}

/** The page if what it is about still exists. */
private fun page(state: AppState): Pair<String, String> {
    val (kind, id) = state.page.substringBefore('/') to state.page.substringAfter('/', "")
    val gym = state.today.gym
    val there = when (kind) {
        "edit" -> gym.routines.any { it.routine.id == id }
        "pick" -> if (id.isEmpty()) gym.live != null else gym.routines.any { it.routine.id == id }
        "past" -> gym.past.any { it.id == id }
        else -> false
    }
    return if (there) kind to id else "" to ""
}

/** True when the workout itself should be drawn, which every look does in its own way. */
internal fun training(state: AppState): Boolean = state.today.gym.live != null && page(state).first.isEmpty()

internal fun gymTitle(state: AppState): String = when (page(state).first) {
    "edit" -> "Routine"
    "pick" -> "Add exercise"
    "past" -> "Workout"
    else -> state.today.gym.live?.name ?: "Workout"
}

// The set being filled in

/** Which set it is and the numbers that will be logged. The same on every look and device. */
internal class Form(
    val lift: LiftState?,
    val set: SetState?,
    val kg: Double,
    val reps: Int,
    val setKg: (Double) -> Unit,
    val setReps: (Int) -> Unit,
    /** Another exercise, or with a number one certain set of it. */
    val pick: (lift: String, number: Int) -> Unit,
    val save: () -> Unit,
    val undo: () -> Unit,
) {
    private val step = lift?.lift?.gear?.stepKg ?: 2.5
    val lessKg = { setKg(kg - step) }
    val moreKg = { setKg(kg + step) }
    val fewer = { setReps(reps - 1) }
    val more = { setReps(reps + 1) }
    val editing: Boolean get() = set?.done == true
    val title: String get() = set?.let { "Set ${it.number}" } ?: "Done"
    val beat: String get() = set?.last?.let { (if (editing) "last " else "beat ") + it.text } ?: ""
    /** "Bench press, 60 × 8" */
    val next: String get() = if (lift == null || set == null) "" else "${lift.lift.name}, ${Text.set(kg, reps)}"
    val plates: String? get() = if (lift?.lift?.gear == Gear.Barbell) app.grindquest.core.Plates.text(kg) else null
}

@Composable
internal fun rememberForm(live: LiveState, actions: Actions): Form {
    // "exercise/number" once someone chose one. Empty means: whatever comes next.
    var chosen by rememberSaveable(live.id) { mutableStateOf("") }
    val name = chosen.substringBefore('/')
    val number = chosen.substringAfter('/', "0").toInt()
    val lift = live.lifts.firstOrNull { it.lift.id == name } ?: live.now
    val set = lift?.sets?.firstOrNull { it.number == number && it.done } ?: lift?.next
    val id = "${live.id}/${lift?.lift?.id}/${set?.number}/${set?.done}"
    var kg by rememberSaveable(id, set?.kg) { mutableStateOf(set?.kg ?: 0.0) }
    var reps by rememberSaveable(id, set?.reps) { mutableIntStateOf(set?.reps ?: 0) }
    return Form(
        lift, set, kg, reps,
        setKg = { kg = it.coerceIn(0.0, 1000.0) },
        setReps = { reps = it.coerceIn(0, 200) },
        pick = { l, n -> chosen = "$l/$n" },
        save = {
            if (lift != null && set != null) {
                val (k, r) = kg to reps
                actions.gym { logSet(lift.lift.id, set.number, k, r) }
                chosen = ""
            }
        },
        undo = {
            if (lift != null && set != null) {
                actions.gym { undoSet(lift.lift.id, set.number) }
                chosen = "${lift.lift.id}/0"
            }
        },
    )
}

// Time

/** Milliseconds of rest left. Changes once a second, and only what reads it is drawn again. */
@Composable
internal fun restLeft(rest: Rest?): Long {
    val clock = LocalClock.current
    val left = remember(rest) { mutableLongStateOf(rest?.left(clock()) ?: 0) }
    LaunchedEffect(rest) {
        while (rest != null && left.longValue > 0) {
            delay((left.longValue - 1) % 1000 + 1)
            left.longValue = rest.left(clock())
        }
    }
    return left.longValue
}

internal fun fraction(rest: Rest?, left: Long): Float = if (rest == null || rest.until <= rest.from) 0f else (left / (rest.until - rest.from).toFloat()).coerceIn(0f, 1f)

internal fun total(rest: Rest?): String = Text.timer(rest?.let { it.until - it.from } ?: 0)

/** "18 min in". Without seconds, so that the rest is the only clock that runs. */
@Composable
internal fun elapsed(start: Long): String {
    val clock = LocalClock.current
    fun minutes() = ((clock() - start) / 60_000).coerceAtLeast(0).toInt()
    val passed = remember(start) { mutableIntStateOf(minutes()) }
    LaunchedEffect(start) {
        // Looks often, because this wait stands still while the device sleeps. It is only drawn again when the minute changes.
        while (true) {
            delay(1000)
            passed.intValue = minutes()
        }
    }
    return "${Text.hoursLong(passed.intValue)} in"
}

// Controls

/** A step button: one step for a tap, and on and on while it's held. */
@Composable
internal fun rememberHold(step: () -> Unit): Triple<MutableInteractionSource, Boolean, () -> Unit> {
    val now by rememberUpdatedState(step)
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    var held by remember { mutableStateOf(false) }
    LaunchedEffect(pressed) {
        if (pressed) {
            held = false
            delay(450)
            while (true) {
                held = true
                now()
                delay(90)
            }
        }
    }
    return Triple(source, pressed) { if (!held) now(); held = false }
}

/** A number that can be tapped and typed over: the first digit takes the place of the old number. Commas and points both work. */
@Composable
internal fun NumberField(value: Double, label: String, style: TextStyle, modifier: Modifier, set: (Double) -> Unit) {
    var typed by remember { mutableStateOf<TextFieldValue?>(null) }
    // The tap that opens the field also puts the cursor somewhere, once or more. Until the next tap or key that is left out,
    // or it would undo that all of the number is selected.
    var fresh by remember { mutableStateOf(false) }
    val shown = typed ?: TextFieldValue(Text.kg(value))
    val focus = LocalFocusManager.current
    BasicTextField(
        shown,
        { new ->
            if (!fresh || new.text != shown.text) {
                fresh = false
                val clean = new.text.replace(',', '.').filter { it.isDigit() || it == '.' }.take(6)
                typed = new.copy(text = clean)
                clean.toDoubleOrNull()?.let(set)
            }
        },
        modifier.semantics { contentDescription = label }.pointerInput(Unit) {
            awaitEachGesture { awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial); fresh = false }
        }.onPreviewKeyEvent { fresh = false; false }.onFocusChanged {
            fresh = it.isFocused
            typed = if (it.isFocused) Text.kg(value).let { text -> TextFieldValue(text, TextRange(0, text.length)) } else null
        },
        textStyle = style, singleLine = true, cursorBrush = SolidColor(style.color),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
    )
}

/** Something that can't be undone asks for a second tap. */
@Composable
internal fun Sure(kit: Kit, label: String, again: String, modifier: Modifier = Modifier, press: () -> Unit) {
    var asked by remember { mutableStateOf(false) }
    LaunchedEffect(asked) { if (asked) { delay(4000); asked = false } }
    kit.Button(if (asked) again else label, asked, modifier) { if (asked) press() else asked = true }
}

@Composable
private fun Beside(content: @Composable RowScope.() -> Unit) =
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { content() }

// The pages every look draws with its own parts

/** Everything in the workout tab but the workout itself. */
@Composable
internal fun GymRows(kit: Kit, state: AppState, actions: Actions, first: Boolean = true, second: Boolean = true) {
    val gym = state.today.gym
    val (kind, id) = page(state)
    Column {
        when (kind) {
            "edit" -> if (first) Edit(kit, gym, gym.routines.first { it.routine.id == id }, actions)
            "pick" -> if (first) Pick(kit, gym, gym.routines.firstOrNull { it.routine.id == id }?.routine, actions)
            "past" -> if (first) Past(kit, gym, id, actions)
            else -> {
                if (first) Routines(kit, gym, actions)
                if (second) Behind(kit, gym, actions)
            }
        }
    }
}

/** The rows of one page fit one column; only the first page is split in two on a wide screen. */
internal fun oneColumn(state: AppState): Boolean = page(state).first.isNotEmpty()

@Composable
private fun Routines(kit: Kit, gym: GymState, actions: Actions) {
    fun start(routine: Routine?) = actions.gym { startWorkout(routine) }
    kit.Group("Routines") {
        gym.routines.forEach { r -> kit.Row(r.routine.name, r.note, "Start", { actions.open(GymPage.edit(r.routine.id)) }) { start(r.routine) } }
        kit.Note(if (gym.routines.isEmpty()) "Make your own routine, or try one of the examples." else "Tap a name to change that routine.")
        Beside {
            kit.Button("New routine", gym.routines.isEmpty(), Modifier.weight(1f)) { actions.gym { actions.open(GymPage.edit(makeRoutine("New routine"))) } }
            kit.Button("Empty workout", false, Modifier.weight(1f)) { start(null) }
        }
    }
    if (gym.routines.isEmpty()) kit.Group("Examples") {
        gym.examples.forEach { r ->
            kit.Row(r.routine.name.removePrefix("Example: "), r.items.joinToString { it.lift.name }, "Start", { copy(r, actions) }) { start(r.routine) }
        }
        kit.Note("Tap the name of an example to make a copy that you can change.")
    }
}

private fun copy(example: RoutineState, actions: Actions) =
    actions.gym { actions.open(GymPage.edit(makeRoutine(example.routine.name.removePrefix("Example: "), example.routine))) }

@Composable
private fun Behind(kit: Kit, gym: GymState, actions: Actions) {
    kit.Group("This week") { kit.Week(gym) }
    kit.Group("History") {
        gym.past.take(12).forEach { p -> kit.Row(p.name, p.note, null, { actions.open(GymPage.past(p.id)) }) {} }
        if (gym.past.isEmpty()) kit.Note("Finished workouts show up here.")
    }
}

@Composable
private fun Edit(kit: Kit, gym: GymState, state: RoutineState, actions: Actions) {
    val routine = state.routine
    var open by rememberSaveable(routine.id) { mutableStateOf("") }
    fun save(plans: List<Plan>) = actions.gym { saveRoutine(routine.copy(plans = plans)) }
    fun change(plan: Plan) = save(routine.plans.map { if (it.lift == plan.lift) plan else it })
    kit.Group("Name") {
        TypedName(kit, routine.id, routine.name, "Name of the routine") { name -> actions.gym { saveRoutine(routine.copy(name = name)) } }
    }
    kit.Group("Exercises") {
        state.items.forEachIndexed { i, (plan, lift) ->
            val rest = if (plan.restSec == 0) "no rest" else "rest ${Text.timer(plan.restSec * 1000L)}"
            kit.Row(lift.name, "${plan.sets} × ${plan.reps}, $rest", if (open == lift.id) "Close" else "Change", null) { open = if (open == lift.id) "" else lift.id }
            if (open == lift.id) {
                kit.Stepper("Sets", "${plan.sets}", { change(plan.copy(sets = plan.sets - 1)) }, { change(plan.copy(sets = plan.sets + 1)) })
                kit.Stepper("Reps", "${plan.reps}", { change(plan.copy(reps = plan.reps - 1)) }, { change(plan.copy(reps = plan.reps + 1)) })
                kit.Stepper("Rest", Text.timer(plan.restSec * 1000L), { change(plan.copy(restSec = plan.restSec - 15)) }, { change(plan.copy(restSec = plan.restSec + 15)) })
                if (gym.own.any { it.id == lift.id }) kit.Row("Weight", lift.gear.title, "Switch", null) {
                    actions.gym { saveLift(lift.copy(gear = Gear.entries[(lift.gear.ordinal + 1) % Gear.entries.size])) }
                }
                Beside {
                    if (i > 0) kit.Button("Move up", false, Modifier.weight(1f)) { save(routine.plans.toMutableList().apply { add(i - 1, removeAt(i)) }) }
                    kit.Button("Remove", false, Modifier.weight(1f)) { save(routine.plans - plan) }
                }
            }
        }
        if (state.items.isEmpty()) kit.Note("Nothing in it yet.")
        Beside { kit.Button("Add exercise", state.items.isEmpty(), Modifier.weight(1f)) { actions.open(GymPage.pick(routine.id)) } }
    }
    Beside {
        Sure(kit, "Delete routine", "Tap to delete", Modifier.weight(1f)) { actions.gym { deleteRoutine(routine.id) }; actions.open(GymPage.HOME) }
        kit.Button("Done", state.items.isNotEmpty(), Modifier.weight(1f)) { actions.open(GymPage.HOME) }
    }
}

/** Keeps what is typed apart from what is saved, so an emptied name doesn't jump back. */
@Composable
internal fun TypedName(kit: Kit, id: String, name: String, hint: String, save: (String) -> Unit) {
    var typed by rememberSaveable(id) { mutableStateOf(name) }
    kit.Field(typed, hint) { typed = it.take(40); if (it.isNotBlank()) save(it) }
}

@Composable
private fun Pick(kit: Kit, gym: GymState, routine: Routine?, actions: Actions) {
    var typed by rememberSaveable { mutableStateOf("") }
    val looking = typed.trim()
    val used = (routine?.plans ?: gym.live?.lifts?.map { it.plan }.orEmpty()).map { it.lift }.toSet()

    fun toggle(lift: Lift) {
        if (routine == null) {
            actions.gym { addToWorkout(Plan(lift.id)) }
            actions.open(GymPage.HOME)
        } else actions.gym {
            saveRoutine(routine.copy(plans = if (lift.id in used) routine.plans.filter { it.lift != lift.id } else routine.plans + Plan(lift.id)))
        }
    }

    @Composable
    fun Found(title: String, lifts: List<Lift>) {
        val shown = lifts.filter { looking.isEmpty() || it.name.contains(looking, ignoreCase = true) }
        if (shown.isNotEmpty()) kit.Group(title) {
            shown.forEach { lift -> kit.Row(lift.name, if (lift.id in used) "Added" else "", if (lift.id in used) "Remove" else "Add", null) { toggle(lift) } }
        }
    }

    Beside { kit.Button("Done", true, Modifier.weight(1f)) { actions.open(GymPage.back(if (routine == null) GymPage.ADD else GymPage.pick(routine.id))) } }
    kit.Group("Find or add your own") {
        kit.Field(typed, "Type a name") { typed = it.take(40) }
        val known = (Lifts.all + gym.own).any { it.name.equals(looking, ignoreCase = true) }
        if (looking.isNotEmpty() && !known) kit.Row(looking, "A new exercise", "Add", null) {
            actions.gym { lift(looking)?.let(::toggle) }
            typed = ""
        }
    }
    Found("Your own", gym.own)
    Lifts.groups.forEach { (title, lifts) -> Found(title, lifts) }
}

@Composable
private fun Past(kit: Kit, gym: GymState, id: String, actions: Actions) {
    val past = gym.past.first { it.id == id }
    kit.Group(past.name) {
        kit.Note(past.note)
        past.lifts.forEach { (lift, sets) -> kit.Row(lift.name, sets.joinToString("   ") { it.text }, null, null) {} }
    }
    Beside {
        Sure(kit, "Delete workout", "Tap to delete", Modifier.weight(1f)) { actions.open(GymPage.HOME); actions.gym { deleteWorkout(id) } }
        kit.Button("Done", true, Modifier.weight(1f)) { actions.open(GymPage.HOME) }
    }
}

/** What stands under every workout going on. */
@Composable
internal fun LiveEnd(kit: Kit, live: LiveState, form: Form, actions: Actions) {
    val left = live.allSets - live.doneSets
    Column(Modifier.fillMaxWidth()) {
        form.lift?.let { lift ->
            Beside {
                kit.Button("Add a set", false, Modifier.weight(1f)) { actions.gym { addSet(lift.lift.id) }; form.pick(lift.lift.id, 0) }
                Sure(kit, "Drop a set", "Tap to drop", Modifier.weight(1f)) { actions.gym { dropSet(lift.lift.id) } }
            }
        }
        Beside { kit.Button("Add exercise", live.lifts.isEmpty(), Modifier.weight(1f)) { actions.open(GymPage.ADD) } }
        if (left == 0 && live.doneSets > 0) Beside { kit.Button("Finish workout", true, Modifier.weight(1f)) { actions.gym { finishWorkout() } } }
        else if (live.doneSets > 0) Beside { Sure(kit, "Finish workout", "${Text.sets(left)} left, finish anyway", Modifier.weight(1f)) { actions.gym { finishWorkout() } } }
        Beside { Sure(kit, "Discard workout", "Tap to throw it away", Modifier.weight(1f)) { actions.gym { discardWorkout() } } }
    }
}

// Watch

/** What each look draws on the watch's workout and food pages. Everything is 260 units wide. */
internal interface WatchKit {
    /** The top of the food page: what is left of the day and the protein to go. */
    @Composable fun Food(day: FoodDay)
    @Composable fun Head(title: String, note: String)
    @Composable fun Choice(title: String, note: String, strong: Boolean, press: () -> Unit)
    /** One screen: the exercise, the set, both numbers and the button that logs it. */
    @Composable fun Set(form: Form)
    /** One screen: the rest that is left, with a way to make it longer or end it. */
    @Composable fun Rest(rest: Rest, left: Long, form: Form, longer: () -> Unit, skip: () -> Unit)
}

@Composable
internal fun WatchGymPage(kit: WatchKit, gym: GymState, actions: Actions) {
    val live = gym.live
    Column(Modifier.size(260.dp).verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
        if (live == null) {
            kit.Head("Workout", gym.note)
            gym.routines.ifEmpty { gym.examples }.forEach { r -> kit.Choice(r.routine.name, r.note, true) { actions.gym { startWorkout(r.routine) } } }
        } else {
            val form = rememberForm(live, actions)
            val left = restLeft(live.rest)
            val rest = live.rest
            Box(Modifier.size(260.dp)) {
                when {
                    rest != null && left > 0 -> kit.Rest(rest, left, form, { actions.gym { moveRest(15) } }, { actions.gym { skipRest() } })
                    form.set != null -> kit.Set(form)
                    else -> Column(Modifier.fillMaxWidth()) {
                        kit.Head(if (live.lifts.isEmpty()) "Empty workout" else "All done", if (live.lifts.isEmpty()) "add exercises on the phone" else Text.sets(live.doneSets))
                        if (live.doneSets > 0) kit.Choice("Finish workout", elapsed(live.start), true) { actions.gym { finishWorkout() } }
                    }
                }
            }
            live.lifts.filter { it.lift.id != form.lift?.lift?.id && !it.done }.forEach { l -> kit.Choice(l.lift.name, l.note, false) { form.pick(l.lift.id, 0) } }
            if (form.set != null) Ending(kit, live, actions)
        }
        Spacer(Modifier.height(48.dp))
    }
}

@Composable
private fun Ending(kit: WatchKit, live: LiveState, actions: Actions) {
    var asked by remember { mutableStateOf(false) }
    LaunchedEffect(asked) { if (asked) { delay(4000); asked = false } }
    val none = live.doneSets == 0
    kit.Choice(if (none) "Discard workout" else "Finish workout", if (asked) "tap again" else if (none) "nothing logged yet" else "${live.doneSets} of ${live.allSets} sets", asked) {
        if (!asked) asked = true else actions.gym { finishWorkout() }
    }
}
