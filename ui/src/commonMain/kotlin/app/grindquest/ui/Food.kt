package app.grindquest.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.grindquest.core.Barcode
import app.grindquest.core.Eating
import app.grindquest.core.Food
import app.grindquest.core.FoodDay
import app.grindquest.core.FoodFinder
import app.grindquest.core.FoodState
import app.grindquest.core.GrindJson
import app.grindquest.core.Helping
import app.grindquest.core.Lookup
import app.grindquest.core.Macros
import app.grindquest.core.Portion
import app.grindquest.core.Slot
import app.grindquest.core.Text
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** Where the food tab is, written as one line of text so that Back and a restart both work. */
data class FoodPage(
    val kind: Kind = Kind.Day,
    /** How many days ago, 0 is today. */
    val back: Int = 0,
    val slot: Slot = Slot.Snack,
    /** The food, the record or the barcode that the page is about. */
    val about: String = "",
) {
    enum class Kind { Day, Add, Log, Change, Code, New, Own, Meal }

    override fun toString() = if (kind == Kind.Day && back == 0) "" else "$PREFIX$kind/$back/$slot/$about"

    /** Where Back leads. Null on the first page. */
    val previous: FoodPage?
        get() = when (kind) {
            Kind.Day -> if (back == 0) null else FoodPage()
            Kind.Add, Kind.Change -> FoodPage(back = back)
            else -> copy(kind = Kind.Add, about = "")
        }

    companion object {
        private const val PREFIX = "food/"
        fun of(text: String): FoodPage {
            val parts = text.removePrefix(PREFIX).split('/', limit = 4)
            if (!text.startsWith(PREFIX) || parts.size < 4) return FoodPage()
            return runCatching { FoodPage(Kind.valueOf(parts[0]), parts[1].toInt().coerceIn(0, 6), Slot.valueOf(parts[2]), parts[3]) }.getOrDefault(FoodPage())
        }

        internal fun write(food: Helping): String = GrindJson.encodeToString(Helping.serializer(), food)
        internal fun read(text: String): Helping? = runCatching { GrindJson.decodeFromString(Helping.serializer(), text) }.getOrNull()
    }
}

/** The page, if what it is about still exists. */
internal fun foodPage(state: AppState): FoodPage {
    val page = FoodPage.of(state.page)
    val food = state.today.food
    val there = when (page.kind) {
        FoodPage.Kind.Change -> dayOf(state, page).eaten.any { it.id == page.about }
        FoodPage.Kind.Own -> food.saved.any { it.id == page.about }
        FoodPage.Kind.Meal -> food.meals.any { it.id == page.about }
        FoodPage.Kind.Log -> FoodPage.read(page.about) != null
        else -> true
    }
    return if (there) page else page.previous ?: FoodPage()
}

/** True when the day itself should be drawn, which every look does in its own way. */
internal fun atFoodDay(state: AppState) = foodPage(state).kind == FoodPage.Kind.Day

internal fun foodDay(state: AppState): FoodDay = dayOf(state, foodPage(state))
private fun dayOf(state: AppState, page: FoodPage): FoodDay = state.today.food.days.let { it[(it.lastIndex - page.back).coerceAtLeast(0)] }

internal fun foodTitle(state: AppState): String {
    val page = foodPage(state)
    return when (page.kind) {
        FoodPage.Kind.Day -> "Food"
        FoodPage.Kind.Add -> page.slot.title
        FoodPage.Kind.Log -> "How much"
        FoodPage.Kind.Change -> "Change it"
        FoodPage.Kind.Code -> "Barcode"
        FoodPage.Kind.New -> "New food"
        FoodPage.Kind.Own -> "Your food"
        FoodPage.Kind.Meal -> "Your meal"
    }
}

/** The way from day to day, and into what was eaten. */
internal class FoodNav(state: AppState, private val actions: Actions) {
    private val page = foodPage(state)
    val day = foodDay(state)
    /** Null at the ends of the week. */
    val earlier: (() -> Unit)? = if (page.back < 6) ({ go(FoodPage(back = page.back + 1)) }) else null
    val later: (() -> Unit)? = if (page.back > 0) ({ go(FoodPage(back = page.back - 1)) }) else null
    fun add(slot: Slot) = go(FoodPage(FoodPage.Kind.Add, page.back, slot))
    fun change(eating: Eating) = go(FoodPage(FoodPage.Kind.Change, page.back, eating.slot, eating.id))
    private fun go(page: FoodPage) = actions.open(page.toString())
}

// Shared parts

@Composable
private fun Beside(content: @Composable RowScope.() -> Unit) =
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { content() }

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun Wrapped(content: @Composable () -> Unit) =
    FlowRow(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { content() }

internal fun Modifier.option(on: Boolean, onClick: () -> Unit) = composed {
    selectable(on, remember { MutableInteractionSource() }, null, role = Role.RadioButton, onClick = onClick)
}

/** A number as it is typed. Stays empty for as long as nothing is typed. */
@Composable
internal fun NumberInput(value: String, label: String, style: TextStyle, modifier: Modifier, set: (String) -> Unit) = BasicTextField(
    value, { new -> set(new.replace(',', '.').filter { it.isDigit() || it == '.' }.take(6)) }, modifier.semantics { contentDescription = label },
    textStyle = style, singleLine = true, cursorBrush = SolidColor(style.color),
    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
)

// The pages every look draws with its own parts

/** Everything in the food tab but the day itself. */
@Composable
internal fun FoodRows(kit: Kit, state: AppState, actions: Actions) {
    val page = foodPage(state)
    val food = state.today.food
    val day = dayOf(state, page)
    fun go(to: FoodPage) = actions.open(to.toString())
    val add = page.copy(kind = FoodPage.Kind.Add, about = "")
    Column {
        when (page.kind) {
            FoodPage.Kind.Day -> {}
            FoodPage.Kind.Add -> Add(kit, state, food, day, page, actions, ::go)
            FoodPage.Kind.Log -> Amount(kit, food, FoodPage.read(page.about)!!, page.slot, "Add", actions, page.about, { go(add.copy(slot = it)) }, ::go, page) { what, slot ->
                actions.food {
                    if (what.food.barcode != null && food(what.food.barcode!!) == null) saveFood(what.food)
                    eat(what, slot, day.date.takeIf { page.back > 0 })
                }
            }
            FoodPage.Kind.Change -> {
                val eating = day.eaten.first { it.id == page.about }
                Amount(kit, food, eating.what, eating.slot, "Save", actions, page.about, { go(FoodPage(back = page.back)) }, ::go, page, remove = { actions.food { removeEaten(eating.id) } }) { what, slot ->
                    actions.food { changeEaten(eating.id, what, slot) }
                }
            }
            FoodPage.Kind.Code -> Code(kit, state.finder, page, actions, ::go)
            FoodPage.Kind.New -> Form(kit, FoodPage.read(page.about)?.food, page.about, true, { go(add) }) { made, keep ->
                actions.food { go(page.copy(kind = FoodPage.Kind.Log, about = FoodPage.write((if (keep) saveFood(made) else made).helping()))) }
            }
            FoodPage.Kind.Own -> {
                val own = food.saved.first { it.id == page.about }
                Form(kit, own, page.about, false, { go(add) }, { actions.food { removeFood(own.id) } }) { made, _ -> actions.food { saveFood(made) }; go(add) }
            }
            FoodPage.Kind.Meal -> Meal(kit, food, page, actions) { go(add) }
        }
    }
}

private val idle = MutableStateFlow(FoodFinder.Status.Idle)

@Composable
private fun Add(kit: Kit, state: AppState, food: FoodState, day: FoodDay, page: FoodPage, actions: Actions, go: (FoodPage) -> Unit) {
    var typed by rememberSaveable { mutableStateOf("") }
    val finder = state.finder
    val status by (finder?.status ?: idle).collectAsState()
    LaunchedEffect(finder) { finder?.prepare() }
    val here = day.slot(page.slot)
    val date = day.date.takeIf { page.back > 0 }

    fun choose(what: Helping) = go(page.copy(kind = FoodPage.Kind.Log, about = FoodPage.write(what)))
    fun log(what: List<Helping>) = actions.food { eat(what, page.slot, date) }

    kit.Group(if (page.back == 0) "Add food" else "Add food, ${if (page.back == 1) "yesterday" else day.label}") {
        kit.Note(if (here.eaten.isEmpty()) "Nothing in ${page.slot.title.lowercase()} yet." else "${here.names}. ${Text.number(here.kcal)} kcal so far.")
        kit.Field(typed, "Search, or type a barcode") { typed = it.take(60) }
        Beside {
            actions.scan?.let { kit.Button("Scan", here.eaten.isEmpty(), Modifier.weight(1f), it) }
            kit.Button("New food", false, Modifier.weight(1f)) { go(page.copy(kind = FoodPage.Kind.New, about = "")) }
            kit.Button("Done", here.eaten.isNotEmpty(), Modifier.weight(1f)) { go(FoodPage(back = page.back)) }
        }
    }

    if (Barcode.looksLike(typed)) {
        val code = Barcode.clean(typed)
        kit.Group("Barcode") {
            if (code == null) kit.Note("That isn't a whole barcode yet. Type all the numbers under it.")
            else kit.Row(code, "", "Look up", null) { go(page.copy(kind = FoodPage.Kind.Code, about = code)) }
        }
    } else if (typed.isNotBlank()) kit.Group("Found") {
        val own = food.saved + food.recent.map { it.what.food }
        val found = remember(typed, status, food) { finder?.search(typed, own.distinctBy { it.id }) ?: emptyList() }
        found.forEach { f -> kit.Row(f.name, f.line, "Choose", { choose(f.helping()) }) { choose(f.helping()) } }
        when (status) {
            FoodFinder.Status.Idle, FoodFinder.Status.Loading -> kit.Note("Getting the food list. This happens once, then it works without a connection.")
            FoodFinder.Status.Failed -> kit.Row("The food list isn't here yet", "It needs a connection, only once", "Try again", null) { finder?.prepare() }
            FoodFinder.Status.Ready -> if (found.isEmpty()) kit.Note("Nothing has that name. Try fewer letters, or add it with New food.")
        }
    } else {
        val before = food.days.getOrNull(food.days.lastIndex - page.back - 1)?.slot(page.slot)
        if (here.eaten.isEmpty() && before?.eaten?.isNotEmpty() == true) kit.Group("Same again") {
            kit.Row("The day before", "${before.names}, ${Text.number(before.kcal)} kcal", "Add", null) { log(before.eaten.map { it.what }) }
        }
        if (food.meals.isNotEmpty() || here.eaten.size > 1) kit.Group("Your meals") {
            food.meals.forEach { meal -> kit.Row(meal.name, meal.note, "Add", { go(page.copy(kind = FoodPage.Kind.Meal, about = meal.id)) }) { log(meal.items) } }
            if (here.eaten.size > 1) Beside {
                kit.Button("Save this as a meal", false, Modifier.weight(1f)) {
                    actions.food { go(page.copy(kind = FoodPage.Kind.Meal, about = saveMeal("My ${page.slot.title.lowercase()}", here.eaten.map { it.what }))) }
                }
            }
        }
        val lately = food.recent(page.slot).take(12)
        if (lately.isNotEmpty()) kit.Group("Eaten lately") {
            lately.forEach { kit.Row(it.what.food.name, "${it.what.amount}, ${it.what.kcal} kcal", "Add", { choose(it.what) }) { log(listOf(it.what)) } }
            kit.Note("Add logs the same amount again. Tap the name for another amount.")
        }
        val rest = food.saved.take(20)
        if (rest.isNotEmpty()) kit.Group("Your own foods") {
            rest.forEach { f -> kit.Row(f.name, f.line, "Choose", { go(page.copy(kind = FoodPage.Kind.Own, about = f.id)) }) { choose(f.helping()) } }
            kit.Note("Tap a name to put its numbers right.")
        }
        if (lately.isEmpty() && rest.isEmpty()) kit.Group("Eaten lately") { kit.Note("What you log shows up here, so next time it takes one tap.") }
    }
}

/** How much of a food, with what is in it said while the number is typed. */
@Composable
private fun Amount(
    kit: Kit, food: FoodState, start: Helping, startSlot: Slot, button: String, actions: Actions, key: String, done: (Slot) -> Unit, go: (FoodPage) -> Unit, page: FoodPage,
    remove: (() -> Unit)? = null, save: (Helping, Slot) -> Unit,
) {
    val kept = food.saved.firstOrNull { it.id == start.food.id }
    val what = if (remove == null) kept ?: start.food else start.food
    val portions: List<Portion?> = (if (what.weighed) listOf(null) else emptyList()) + (what.portions + listOfNotNull(start.portion)).distinctBy { it.name }
    var chosen by rememberSaveable(key) { mutableIntStateOf(portions.indexOfFirst { it?.name == start.portion?.name }.coerceAtLeast(0)) }
    var count by rememberSaveable(key) { mutableDoubleStateOf(start.count) }
    var slot by rememberSaveable(key) { mutableStateOf(startSlot) }
    val portion = portions[chosen.coerceAtMost(portions.lastIndex)]
    val helping = Helping(what, 0.0, portion).counted(count)
    val step = if (portion == null) 10.0 else 0.5

    kit.Group(what.name) {
        kit.Note(what.line)
        if (portions.size > 1) kit.Choice(portions.map { p -> if (p == null) (if (what.liquid) "ml" else "Grams") else "${p.name.replaceFirstChar(Char::uppercase)}, ${Text.kg(p.grams)} ${what.unit}" }, chosen) { i ->
            // The amount stays about the same in the new unit.
            count = if (portions[i] == null) helping.grams.roundToInt().toDouble() else (helping.grams / portions[i]!!.grams * 2).roundToInt().coerceAtLeast(1) / 2.0
            chosen = i
        }
        kit.Amount(count, if (portion == null) what.unit else Text.many(portion.name, count), { count = (count - step).coerceAtLeast(0.0) }, { count = (count + step).coerceAtMost(9999.0) }) { count = it }
        kit.Facts(helping.macros)
        if (what.credit.isNotEmpty()) kit.Note("Numbers from ${what.credit}.")
        if (what.doubtful) kit.Note("These numbers don't add up. Check them against the label before you count on them.")
    }
    kit.Group("Goes to") { kit.Choice(Slot.entries.map { it.title }, slot.ordinal) { slot = Slot.entries[it] } }
    Beside {
        if (remove != null) kit.Button("Remove", false, Modifier.weight(1f)) { done(slot); remove() }
        else kit.Button("Cancel", false, Modifier.weight(1f)) { done(startSlot) }
        kit.Button(button, true, Modifier.weight(1f)) { if (helping.grams > 0) { save(helping, slot); done(slot) } }
    }
    if (remove == null && kept != null) Beside { kit.Button("Change its numbers", false, Modifier.weight(1f)) { go(page.copy(kind = FoodPage.Kind.Own, about = kept.id)) } }
}

@Composable
private fun Code(kit: Kit, finder: FoodFinder?, page: FoodPage, actions: Actions, go: (FoodPage) -> Unit) {
    val code = page.about
    var tries by remember { mutableIntStateOf(0) }
    var offline by remember { mutableStateOf(false) }
    fun type(food: Food?) = go(page.copy(kind = FoodPage.Kind.New, about = FoodPage.write(Helping(food ?: Food("", "", Macros(), barcode = code), 100.0))))
    LaunchedEffect(code, tries) {
        offline = false
        var kept: Food? = null
        actions.food { kept = food(code) }
        val found = kept?.let { Lookup.Found(it) } ?: withContext(Dispatchers.IO) { finder?.product(code) ?: Lookup.Unknown }
        when (found) {
            is Lookup.Found -> go(page.copy(kind = FoodPage.Kind.Log, about = FoodPage.write(found.food.helping())))
            is Lookup.Partly -> type(found.food)
            Lookup.Unknown -> type(null)
            Lookup.Offline -> offline = true
        }
    }
    kit.Group(code) {
        if (!offline) kit.Note("Looking it up.")
        else {
            kit.Note("There's no connection right now, so this one can't be looked up.")
            Beside {
                kit.Button("Type it in", false, Modifier.weight(1f)) { type(null) }
                kit.Button("Try again", true, Modifier.weight(1f)) { tries++ }
            }
        }
    }
}

private val BASES = listOf("100 g", "100 ml", "One portion")

/** A label, typed in once. [start] holds what is already known about it. */
@Composable
private fun Form(kit: Kit, start: Food?, key: String, fresh: Boolean, cancel: () -> Unit, remove: (() -> Unit)? = null, save: (Food, keep: Boolean) -> Unit) {
    fun shown(value: Double?) = if (value == null || (value == 0.0 && start?.per100 == Macros())) "" else Text.kg((value * 10).roundToInt() / 10.0)
    var name by rememberSaveable(key) { mutableStateOf(start?.name ?: "") }
    var basis by rememberSaveable(key) { mutableIntStateOf(if (start?.weighed == false) 2 else if (start?.liquid == true) 1 else 0) }
    var kcal by rememberSaveable(key) { mutableStateOf(shown(start?.per100?.kcal)) }
    var protein by rememberSaveable(key) { mutableStateOf(shown(start?.per100?.protein)) }
    var carbs by rememberSaveable(key) { mutableStateOf(shown(start?.per100?.carbs)) }
    var fat by rememberSaveable(key) { mutableStateOf(shown(start?.per100?.fat)) }
    var piece by rememberSaveable(key) { mutableStateOf("") }
    var missing by remember(key) { mutableStateOf("") }

    val sum = Macros.energy(protein.number, carbs.number, fat.number).roundToInt()

    fun made(): Food? {
        missing = if (name.isBlank()) "Give it a name first." else if (kcal.isEmpty() && sum == 0) "Type in at least its kcal." else ""
        if (missing.isNotEmpty()) return null
        val typed = Macros(if (kcal.isEmpty()) sum.toDouble() else kcal.number, protein.number, carbs.number, fat.number)
        val weight = piece.number
        val base = start ?: Food("", name, typed)
        val others = base.portions.filter { it.name != Food.WHOLE }
        return when {
            basis == 2 && weight == 0.0 -> Food.whole(base.id, name, typed).copy(barcode = base.barcode, made = base.made, credit = base.credit)
            basis == 2 -> base.copy(name = name, per100 = typed * (100 / weight), portions = listOf(Portion(Food.WHOLE, weight)) + others, weighed = true)
            else -> base.copy(name = name, per100 = typed, liquid = basis == 1, weighed = true, portions = listOfNotNull(if (weight > 0) Portion("piece", weight) else null) + others)
        }
    }

    kit.Group(if (fresh) "From the label" else "Its numbers") {
        when {
            !fresh -> kit.Note("What you already logged stays as it was.")
            start?.barcode == null -> {}
            Barcode.ofShop(start.barcode!!) -> kit.Note("The shop printed this barcode itself, so it can't be looked up.")
            start.credit.isNotEmpty() -> kit.Note("${start.credit} knows this one, but not all of its numbers. Fill in the rest from the label.")
            else -> kit.Note("Nobody has added this barcode yet. Type the label in once, and next time it's found.")
        }
        kit.Field(name, "Name") { name = it.take(60) }
        kit.Note("The numbers are for")
        kit.Choice(BASES, basis) { basis = it }
        kit.Line("Energy", "kcal", kcal) { kcal = it }
        kit.Line("Protein", "g", protein) { protein = it }
        kit.Line("Carbs", "g", carbs) { carbs = it }
        kit.Line("Fat", "g", fat) { fat = it }
        kit.Line(if (basis == 2) "Portion weighs, if known" else "One piece weighs, if known", if (basis == 1) "ml" else "g", piece) { piece = it }
        if (kcal.isEmpty() && sum > 0) kit.Note("Without a number for energy, it counts as ${Text.number(sum)} kcal.")
        else if (kcal.number > 0 && sum > 0 && kotlin.math.abs(sum - kcal.number) > maxOf(40.0, kcal.number * 0.25)) kit.Note("Protein, carbs and fat add up to about ${Text.number(sum)} kcal. Check the label once more.")
        if (missing.isNotEmpty()) kit.Note(missing)
    }
    if (fresh) {
        Beside { kit.Button("Save it", true, Modifier.weight(1f)) { made()?.let { save(it, true) } } }
        Beside {
            kit.Button("Cancel", false, Modifier.weight(1f), cancel)
            kit.Button("Just this once", false, Modifier.weight(1f)) { made()?.let { save(it.copy(barcode = null, id = "once"), false) } }
        }
    } else Beside {
        Sure(kit, "Delete it", "Tap to delete", Modifier.weight(1f)) { cancel(); remove?.invoke() }
        kit.Button("Save", true, Modifier.weight(1f)) { made()?.let { save(it, true) } }
    }
}

private val String.number: Double get() = toDoubleOrNull() ?: 0.0

@Composable
private fun Meal(kit: Kit, food: FoodState, page: FoodPage, actions: Actions, done: () -> Unit) {
    val meal = food.meals.first { it.id == page.about }
    var open by rememberSaveable(meal.id) { mutableIntStateOf(-1) }
    fun save(items: List<Helping>) = actions.food { saveMeal(meal.name, items, meal.id) }
    kit.Group("Name") { TypedName(kit, meal.id, meal.name, "Name of the meal") { name -> actions.food { saveMeal(name, meal.items, meal.id) } } }
    kit.Group("Foods") {
        meal.items.forEachIndexed { i, item ->
            fun change(count: Double) = save(meal.items.toMutableList().also { it[i] = item.counted(count) })
            val step = if (item.portion == null) 10.0 else 0.5
            kit.Row(item.food.name, "${item.amount}, ${item.kcal} kcal", if (open == i) "Close" else "Change", null) { open = if (open == i) -1 else i }
            if (open == i) {
                kit.Amount(item.count, item.portion?.let { Text.many(it.name, item.count) } ?: item.food.unit, { if (item.count > step) change(item.count - step) }, { change(item.count + step) }) { if (it > 0) change(it) }
                if (meal.items.size > 1) Beside { kit.Button("Remove", false, Modifier.weight(1f)) { open = -1; save(meal.items - item) } }
            }
        }
        kit.Facts(meal.total)
    }
    Beside {
        Sure(kit, "Delete meal", "Tap to delete", Modifier.weight(1f)) { done(); actions.food { removeMeal(meal.id) } }
        kit.Button("Done", true, Modifier.weight(1f)) { done() }
    }
}

// Watch

/** What is left of the day, and everything that can be logged without typing. */
@Composable
internal fun WatchFoodPage(kit: WatchKit, food: FoodState, actions: Actions) {
    Column(Modifier.size(260.dp).verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
        kit.Food(food.today)
        if (food.undo.isNotEmpty()) kit.Choice("Take back", food.undo.singleOrNull()?.what?.food?.name ?: "${food.undo.size} foods, ${Text.number(food.undo.sumOf { it.what.kcal })} kcal", false) { actions.food { undoEaten() } }
        food.meals.take(8).forEach { meal -> kit.Choice(meal.name, meal.note, true) { actions.food { eat(meal.items) } } }
        food.recent(food.slot).take(8).forEach { kit.Choice(it.what.food.name, "${it.what.amount}, ${it.what.kcal} kcal", food.meals.isEmpty()) { actions.food { eat(it.what) } } }
        if (food.meals.isEmpty() && food.recent.isEmpty()) kit.Choice("Nothing to pick yet", "start on the phone", false) {}
        Spacer(Modifier.height(48.dp))
    }
}
