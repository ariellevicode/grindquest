package app.grindquest.core

import kotlinx.serialization.Serializable
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.roundToInt

/** Energy in kcal, the rest in grams. */
@Serializable
data class Macros(val kcal: Double = 0.0, val protein: Double = 0.0, val carbs: Double = 0.0, val fat: Double = 0.0) {
    operator fun plus(other: Macros) = Macros(kcal + other.kcal, protein + other.protein, carbs + other.carbs, fat + other.fat)
    operator fun times(by: Double) = Macros(kcal * by, protein * by, carbs * by, fat * by)

    /** "31 g protein, 0 g carbs, 4 g fat" */
    val text: String get() = "${protein.roundToInt()} g protein, ${carbs.roundToInt()} g carbs, ${fat.roundToInt()} g fat"

    fun tidy() = Macros(kcal.within(9000.0), protein.within(1000.0), carbs.within(1000.0), fat.within(1000.0))

    companion object {
        /** The energy in protein, carbs and fat: 4, 4 and 9 kcal a gram. */
        fun energy(protein: Double, carbs: Double, fat: Double) = 4 * protein + 4 * carbs + 9 * fat
        private fun Double.within(most: Double) = if (isNaN()) 0.0 else coerceIn(0.0, most)
    }
}

fun List<Macros>.total(): Macros = fold(Macros(), Macros::plus)

/** Something to count by instead of weighing: "slice" of 30 g. */
@Serializable
data class Portion(val name: String, val grams: Double)

/**
 * A food, with what is in 100 g or 100 ml of it, the way a label says it. When nobody knows what a
 * portion weighs, [weighed] is false and 100 stands for one whole portion.
 */
@Serializable
data class Food(
    val id: String,
    val name: String,
    val per100: Macros,
    val brand: String = "",
    val portions: List<Portion> = emptyList(),
    val barcode: String? = null,
    val liquid: Boolean = false,
    val weighed: Boolean = true,
    /** Who the numbers come from, when nobody here typed them. */
    val credit: String = "",
    val made: Long = 0,
) {
    val unit: String get() = if (liquid) "ml" else "g"

    /** "360 kcal in 100 g" */
    val note: String get() = "${per100.kcal.roundToInt()} kcal in ${if (weighed) "100 $unit" else "a portion"}"
    val line: String get() = if (brand.isEmpty() || name.contains(brand, ignoreCase = true)) note else "$brand, $note"

    /** A label whose energy doesn't fit its protein, carbs and fat was probably read or typed wrong. */
    val doubtful: Boolean
        get() {
            val sum = Macros.energy(per100.protein, per100.carbs, per100.fat)
            return weighed && (per100.kcal > 910 || per100.protein + per100.carbs + per100.fat > 105 || (sum > per100.kcal * 1.35 + 25 && sum - per100.kcal > 40))
        }

    /** How much to start from: what the food is usually counted in. */
    fun helping(): Helping = portions.firstOrNull()?.let { Helping(this, it.grams, it) } ?: Helping(this, 100.0)

    fun tidy() = copy(
        name = name.trim().replace(Regex("\\s+"), " ").take(80).ifEmpty { "Food" },
        brand = brand.trim().take(40),
        per100 = per100.tidy(),
        portions = portions.filter { it.grams > 0 && it.name.isNotBlank() }.take(8),
    )

    companion object {
        const val WHOLE = "portion"

        /** Something eaten out, or a label that only speaks of portions. */
        fun whole(id: String, name: String, of: Macros) = Food(id, name, of, portions = listOf(Portion(WHOLE, 100.0)), weighed = false)
    }
}

/** A food and how much of it. [portion] is what it was counted in, or null for plain grams. */
@Serializable
data class Helping(val food: Food, val grams: Double, val portion: Portion? = null) {
    val macros: Macros get() = food.per100 * (grams / 100)
    val kcal: Int get() = macros.kcal.roundToInt()
    val count: Double get() = grams / (portion?.grams ?: 1.0)

    /** "150 g", "2 slices, 60 g", "1 portion" */
    val amount: String
        get() {
            val weight = "${Text.kg(round(grams))} ${food.unit}"
            val counted = portion?.let { "${Text.kg(round(count))} ${Text.many(it.name, count)}" }
            return when {
                counted == null -> weight
                food.weighed -> "$counted, $weight"
                else -> counted
            }
        }

    fun counted(count: Double) = copy(grams = (count * (portion?.grams ?: 1.0)).coerceIn(0.0, 10_000.0))
    fun tidy() = copy(food = food.tidy(), grams = grams.coerceIn(0.0, 10_000.0))

    private fun round(value: Double) = if (abs(value) >= 20) value.roundToInt().toDouble() else (value * 100).roundToInt() / 100.0
}

/** The parts of a day. What is logged goes to the one that fits the time, and can be moved. */
enum class Slot(val title: String, private val from: Int, internal val usual: Int) {
    Breakfast("Breakfast", 4 * 60, 8 * 60),
    Lunch("Lunch", 11 * 60 + 30, 13 * 60),
    Snack("Snacks", 15 * 60 + 30, 17 * 60),
    Dinner("Dinner", 18 * 60, 19 * 60 + 30);

    companion object {
        fun at(minute: Int): Slot = entries.lastOrNull { minute >= it.from && minute < 23 * 60 } ?: Snack
    }
}

@Serializable
data class Eaten(val day: String, val slot: Slot, val time: Long, val what: Helping)

/** Foods that are often eaten together, logged with one tap. */
@Serializable
data class SavedMeal(val id: String, val name: String, val items: List<Helping>, val made: Long = 0) {
    val total: Macros get() = items.map { it.macros }.total()
    /** "3 foods, 540 kcal" */
    val note: String get() = "${if (items.size == 1) "1 food" else "${items.size} foods"}, ${Text.number(total.kcal.roundToInt())} kcal"
}

// What the screens show.

data class FoodState(
    /** The last seven days, ending with today. */
    val days: List<FoodDay>,
    val meals: List<SavedMeal>,
    /** Scanned or typed in once, newest first. */
    val saved: List<Food>,
    val recent: List<Recent>,
    val slot: Slot,
    /** What the latest tap logged today, while it can still be taken back from the wrist. */
    val undo: List<Eating>,
) {
    val today: FoodDay get() = days.last()
    fun day(date: LocalDate?): FoodDay = days.firstOrNull { it.date == date } ?: today

    /** What was eaten lately, starting with what usually goes with this part of the day. */
    fun recent(slot: Slot): List<Recent> = recent.sortedByDescending { slot in it.slots }
}

data class Recent(val what: Helping, val slots: Set<Slot>)

data class FoodDay(val date: LocalDate, val label: String, val eaten: List<Eating>, val goals: Goals) {
    val total: Macros = eaten.map { it.what.macros }.total()
    val kcal: Int get() = total.kcal.roundToInt()
    val empty: Boolean get() = eaten.isEmpty()
    val fraction: Float get() = (total.kcal / goals.kcal).toFloat().coerceIn(0f, 1f)
    val amount: String get() = Text.number(kcal)
    val goal: String get() = Text.number(goals.kcal)

    /** "760 left". Going over is said, never scolded. */
    val note: String get() = left(kcal, goals.kcal, "")

    val protein = MacroState("Protein", total.protein, goals.protein, aim = true)
    val carbs = MacroState("Carbs", total.carbs, goals.carbs, aim = false)
    val fat = MacroState("Fat", total.fat, goals.fat, aim = false)
    val macros: List<MacroState> get() = listOf(protein, carbs, fat)

    val slots: List<SlotState> = Slot.entries.map { slot -> SlotState(slot, eaten.filter { it.slot == slot }) }
    fun slot(slot: Slot): SlotState = slots[slot.ordinal]

    internal companion object {
        fun left(have: Int, goal: Int, unit: String) = when {
            have < goal -> "${Text.number(goal - have)}$unit left"
            have == goal -> "right at the goal"
            else -> "${Text.number(have - goal)}$unit over"
        }
    }
}

/** Protein is something to reach, so it says "to go". Carbs and fat are an allowance, so they say "left". */
data class MacroState(val name: String, private val exact: Double, val goal: Int, private val aim: Boolean) {
    val grams: Int get() = exact.roundToInt()
    val fraction: Float get() = (exact / goal).toFloat().coerceIn(0f, 1f)
    val done: Boolean get() = grams >= goal
    val text: String get() = "$grams of $goal g"
    val note: String
        get() = when {
            !aim -> FoodDay.left(grams, goal, " g")
            done -> "goal reached"
            else -> "${goal - grams} g to go"
        }
}

data class SlotState(val slot: Slot, val eaten: List<Eating>) {
    val total: Macros get() = eaten.map { it.what.macros }.total()
    val kcal: Int get() = total.kcal.roundToInt()
    /** "Pita, hummus and 2 more" */
    val names: String
        get() = when (eaten.size) {
            0 -> "Nothing yet"
            1 -> eaten[0].what.food.name
            2 -> "${eaten[0].what.food.name}, ${eaten[1].what.food.name}"
            else -> "${eaten[0].what.food.name}, ${eaten[1].what.food.name} and ${eaten.size - 2} more"
        }
}

data class Eating(val id: String, val slot: Slot, val minute: Int, val what: Helping)

/** The food records, decoded once. [Quest] does the locking and the writing. */
internal class FoodIndex {
    val foods = HashMap<String, Food>()
    val meals = HashMap<String, SavedMeal>()
    val days = HashMap<LocalDate, HashMap<String, Eaten>>()
    private val dayOf = HashMap<String, LocalDate>()
    private var lately: List<Recent>? = null

    fun eaten(id: String): Eaten? = dayOf[id]?.let { days[it]?.get(id) }

    fun keep(id: String, eaten: Eaten?) {
        lately = null
        dayOf.remove(id)?.let { days[it]?.remove(id) }
        val day = eaten?.let { runCatching { LocalDate.parse(it.day) }.getOrNull() } ?: return
        days.getOrPut(day, ::HashMap)[id] = eaten
        dayOf[id] = day
    }

    fun on(day: LocalDate): List<Pair<String, Eaten>> = days[day].orEmpty().toList().sortedBy { it.second.time }

    /** Food counts toward a day once it is being logged, that day or in the week before. */
    fun counts(day: LocalDate): Boolean = (0L..6L).any { days[day.minusDays(it)]?.isNotEmpty() == true }

    fun recent(): List<Recent> = lately ?: run {
        val slots = HashMap<String, MutableSet<Slot>>()
        val latest = LinkedHashMap<String, Helping>()
        days.values.flatMap { it.values }.sortedByDescending { it.time }.forEach { eaten ->
            val key = eaten.what.food.let { "${it.id}/${it.name}" }
            slots.getOrPut(key, ::HashSet) += eaten.slot
            latest.putIfAbsent(key, eaten.what)
        }
        latest.entries.take(MOST).map { Recent(it.value, slots.getValue(it.key)) }.also { lately = it }
    }

    private companion object { const val MOST = 40 }
}
