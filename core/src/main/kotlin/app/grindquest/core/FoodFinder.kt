package app.grindquest.core

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors
import java.util.zip.GZIPInputStream

/** Fetches a page. Throws when there is no connection. */
fun interface Http {
    class Answer(val code: Int, val text: String)
    fun get(url: String): Answer

    companion object {
        /** Says that an app is asking, and nothing about who uses it. */
        private const val AGENT = "food-log-app/1.0"

        val real = Http { url ->
            val connection = URL(url).openConnection() as HttpURLConnection
            try {
                connection.connectTimeout = 10_000
                connection.readTimeout = 30_000
                connection.setRequestProperty("User-Agent", AGENT)
                connection.setRequestProperty("Accept", "application/json")
                connection.setRequestProperty("Accept-Encoding", "gzip")
                val code = connection.responseCode
                val body = if (code < 400) connection.inputStream else connection.errorStream
                val plain = if (connection.contentEncoding.equals("gzip", ignoreCase = true)) body?.let(::GZIPInputStream) else body
                Answer(code, plain?.use { it.readBytes().decodeToString() }.orEmpty())
            } finally {
                connection.disconnect()
            }
        }
    }
}

/** What looking up a barcode came to. */
sealed interface Lookup {
    /** Everything needed to log it. */
    data class Found(val food: Food) : Lookup
    /** The product is known, but not all of its numbers. */
    data class Partly(val food: Food) : Lookup
    data object Unknown : Lookup
    data object Offline : Lookup
}

/** Finds foods: in the ministry's list, kept in [folder], and one product at a time by its barcode. */
class FoodFinder(private val folder: File, private val http: Http = Http.real) {
    enum class Status { Idle, Loading, Ready, Failed }

    private val state = MutableStateFlow(Status.Idle)
    val status: StateFlow<Status> get() = state
    private val worker = Executors.newSingleThreadExecutor { Thread(it, "foods").apply { isDaemon = true } }
    private val file get() = File(folder, "foods-il.tsv")
    @Volatile private var table: FoodTable? = null
    val size: Int get() = table?.size ?: 0

    /** Gets the list ready: from this device, or the first time from data.gov.il. Safe to call often. */
    fun prepare() {
        val before = state.value
        if (before == Status.Loading || before == Status.Ready || !state.compareAndSet(before, Status.Loading)) return
        worker.execute { state.value = if (runCatching(::load).getOrDefault(false)) Status.Ready else Status.Failed }
    }

    private fun load(): Boolean {
        if (file.exists()) FoodTable.read(file.readText()).takeIf { it.size > 0 }?.let { table = it; return true }
        val foods = http.get(FoodTable.FOODS).also { if (it.code != 200) return false }
        val weights = http.get(FoodTable.WEIGHTS).also { if (it.code != 200) return false }
        val fresh = FoodTable.parse(foods.text, weights.text)
        if (fresh.size == 0) return false
        folder.mkdirs()
        val next = File(folder, file.name + ".new")
        next.writeText(fresh.save())
        if (!next.renameTo(file)) { file.delete(); next.renameTo(file) }
        table = fresh
        return true
    }

    /** Own foods first, then the ministry's list. */
    fun search(query: String, own: List<Food>): List<Food> {
        val wanted = FoodTable.plain(query).split(' ').filter { it.isNotEmpty() }
        if (wanted.isEmpty()) return emptyList()
        val mine = own.filter { food -> " ${FoodTable.plain("${food.name} ${food.brand}")}".let { words -> wanted.all { " $it" in words } } }
            .sortedByDescending { FoodTable.plain(it.name).startsWith(wanted[0]) }
        val known = mine.mapTo(HashSet()) { it.id }
        return mine + table?.search(query).orEmpty().filter { it.id !in known }
    }

    /** Asks Open Food Facts about one product. Blocks, so not for the screen's own thread. */
    fun product(barcode: String): Lookup {
        val code = Barcode.clean(barcode) ?: return Lookup.Unknown
        if (Barcode.ofShop(code)) return Lookup.Unknown
        val answer = runCatching { http.get("$PRODUCT$code.json?fields=$FIELDS") }.getOrNull() ?: return Lookup.Offline
        if (answer.code == 404) return Lookup.Unknown
        if (answer.code != 200) return Lookup.Offline
        return runCatching { product(code, answer.text) }.getOrDefault(Lookup.Offline)
    }

    companion object {
        const val OPEN_FOOD_FACTS = "Open Food Facts"
        private const val PRODUCT = "https://world.openfoodfacts.org/api/v2/product/"
        private const val FIELDS = "code,product_name,product_name_he,product_name_en,brands,quantity,serving_quantity,nutriments"

        internal fun product(code: String, text: String): Lookup {
            val product = (GrindJson.parseToJsonElement(text).jsonObject["product"] as? JsonObject) ?: return Lookup.Unknown
            val name = listOf("product_name", "product_name_he", "product_name_en").firstNotNullOfOrNull { product.text(it) }
            val numbers = product["nutriments"] as? JsonObject ?: JsonObject(emptyMap())
            // Some products only have their energy in kJ.
            val kcal = numbers.number("energy-kcal_100g") ?: numbers.number("energy_100g")?.let { it / 4.184 }
            val protein = numbers.number("proteins_100g")
            val carbs = numbers.number("carbohydrates_100g")
            val fat = numbers.number("fat_100g")
            if (name == null && kcal == null) return Lookup.Unknown
            val pack = product.text("quantity")?.let(::size)
            val portions = listOfNotNull(
                product.number("serving_quantity")?.takeIf { it > 0 && it != pack?.first }?.let { Portion("serving", it) },
                pack?.let { Portion("pack", it.first) },
            )
            val food = Food(
                id = "code-$code", name = name ?: "", per100 = Macros(kcal ?: 0.0, protein ?: 0.0, carbs ?: 0.0, fat ?: 0.0),
                brand = product.text("brands")?.substringBefore(',')?.trim().orEmpty(), portions = portions, barcode = code, liquid = pack?.second == true,
                credit = OPEN_FOOD_FACTS,
            )
            val whole = name != null && kcal != null && protein != null && carbs != null && fat != null
            return if (whole) Lookup.Found(food) else Lookup.Partly(food)
        }

        /** "80 g", "1.5 L", "250 מ"ל": the grams or millilitres, and whether it is a liquid. */
        internal fun size(text: String): Pair<Double, Boolean>? {
            val found = Regex("(\\d+(?:[.,]\\d+)?)\\s*(kg|ק\"ג|gr?|גרם|ג'|ml|מ\"ל|cl|liter|litre|l|ליטר)(?![a-zא-ת])").find(text.lowercase()) ?: return null
            val amount = found.groupValues[1].replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 } ?: return null
            return when (found.groupValues[2]) {
                "kg", "ק\"ג" -> amount * 1000 to false
                "g", "gr", "גרם", "ג'" -> amount to false
                "ml", "מ\"ל" -> amount to true
                "cl" -> amount * 10 to true
                else -> amount * 1000 to true
            }
        }

        private fun JsonObject.text(name: String): String? = (this[name] as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
        private fun JsonObject.number(name: String): Double? = this[name].asNumber()
        private fun JsonElement?.asNumber(): Double? = (this as? JsonPrimitive)?.contentOrNull?.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0 }
    }
}
