package app.grindquest.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull

/**
 * The Israeli National Nutrition Database of the Ministry of Health: 4,600 foods in Hebrew and
 * English, from raw vegetables to cooked dishes and Israeli brands. It is downloaded once from
 * data.gov.il and searched on the device, so what someone looks for never leaves it.
 * Terms: https://data.gov.il/he/terms-of-use
 */
class FoodTable(private val rows: List<Row>) {
    class Row(val code: String, val hebrew: String, val english: String, val per100: Macros, val portions: List<Portion>) {
        /** Every word after a space, so that a search only has to look for " word". */
        internal val hebrewWords = " " + plain(hebrew)
        internal val englishWords = " " + plain(english)
    }

    val size: Int get() = rows.size

    /** Foods with every word of [query] at the start of one of theirs, the plainest name first. */
    fun search(query: String, most: Int = 40): List<Food> {
        val wanted = plain(query).split(' ').filter { it.isNotEmpty() }
        if (wanted.isEmpty()) return emptyList()
        val hebrew = query.any { it in 'א'..'ת' }
        val terms = wanted.map { " $it" }
        return rows.mapNotNull { row ->
            val words = if (hebrew) row.hebrewWords else row.englishWords
            if (terms.all { it in words }) row to score(words, terms) else null
        }.sortedBy { it.second }.take(most).map { (row, _) ->
            Food("il-${row.code}", (if (hebrew) row.hebrew else row.english).ifEmpty { row.hebrew }, row.per100, portions = row.portions, credit = CREDIT)
        }
    }

    /** Lower is better: the food itself before a dish with it, whole words before beginnings, short before long. */
    private fun score(words: String, terms: List<String>): Int {
        val first = if (words.startsWith(terms[0])) 0 else 400
        val whole = terms.count { "$it " !in "$words " } * 150
        return first + whole + words.length
    }

    /** One line a food, tabs between the parts. */
    fun save(): String = buildString {
        for (r in rows) {
            append(r.code).append('\t').append(r.hebrew).append('\t').append(r.english)
            with(r.per100) { listOf(kcal, protein, carbs, fat) }.forEach { append('\t').append(it) }
            r.portions.forEach { append('\t').append(it.name).append('=').append(it.grams) }
            append('\n')
        }
    }

    companion object {
        const val CREDIT = "Israeli Ministry of Health"
        private const val API = "https://data.gov.il/api/3/action/datastore_search?limit=32000&resource_id="
        const val FOODS = API + "c3cb0630-0650-46c1-a068-82d575c094b2&fields=Code,smlmitzrach,shmmitzrach,english_name,food_energy,protein,carbohydrates,total_fat"
        const val WEIGHTS = API + "755d28c0-75f7-40e1-9c8c-ecdd106f9b2d&fields=mmitzrach,mida,mishkal"

        fun read(text: String): FoodTable = FoodTable(
            text.lineSequence().filter { it.isNotEmpty() }.mapNotNull { line ->
                val parts = line.split('\t')
                if (parts.size < 7) return@mapNotNull null
                val (kcal, protein, carbs, fat) = parts.subList(3, 7).map { it.toDoubleOrNull() ?: return@mapNotNull null }
                val portions = parts.drop(7).map { Portion(it.substringBeforeLast('='), it.substringAfterLast('=').toDoubleOrNull() ?: 0.0) }
                Row(parts[0], parts[1], parts[2], Macros(kcal, protein, carbs, fat), portions)
            }.toList(),
        )

        /** From what the ministry's two lists answer: the foods, and what a cup or slice of each weighs. */
        fun parse(foods: String, weights: String): FoodTable {
            val portions = GrindJson.decodeFromString(Page.serializer(WeightRow.serializer()), weights).result.records
                .groupBy { it.mmitzrach.text }
                .mapValues { (_, rows) ->
                    rows.mapNotNull { row ->
                        val at = Units.order(row.mida.text) ?: return@mapNotNull null
                        val grams = row.mishkal?.doubleOrNull?.takeIf { it > 0 } ?: return@mapNotNull null
                        at to Portion(Units.name(row.mida.text)!!, grams)
                    }.sortedBy { it.first }.map { it.second }.distinctBy { it.name }.take(6)
                }
            val rows = GrindJson.decodeFromString(Page.serializer(FoodRow.serializer()), foods).result.records.mapNotNull { row ->
                val hebrew = row.shmmitzrach.text.clean()
                val english = row.english_name.text.clean().replace(SURVEY, "")
                val kcal = row.food_energy?.doubleOrNull ?: return@mapNotNull null
                // Averages of whole questionnaire answers, not foods.
                if (hebrew.isEmpty() || hebrew.startsWith("FFQ") || english.startsWith("FFQ") || row.smlmitzrach.text.startsWith("900000")) return@mapNotNull null
                fun grams(value: JsonPrimitive?) = value?.doubleOrNull ?: 0.0
                Row(row.Code.text, hebrew, english, Macros(kcal, grams(row.protein), grams(row.carbohydrates), grams(row.total_fat)), portions[row.Code.text].orEmpty())
            }
            return FoodTable(rows)
        }

        /** Lower case, without vowel points, and with a space for everything that isn't a letter or digit. */
        internal fun plain(text: String): String = buildString {
            for (c in text.lowercase()) when {
                c.isLetterOrDigit() || c == '%' || c == '.' -> append(c)
                c in '\u0591'..'\u05C7' || c in "'\"׳״" -> {}
                isNotEmpty() && last() != ' ' -> append(' ')
            }
        }.trimEnd()

        /** "not specified as to form" and the like, which only the people behind the survey need. */
        private val SURVEY = Regex(",? ?\\b(NS as to [^,]*|NFS)\\b", RegexOption.IGNORE_CASE)
        private fun String.clean() = replace(Regex("[\\t\\n\\r ]+"), " ").trim()
        private val JsonPrimitive?.text: String get() = this?.contentOrNull.orEmpty()
    }

    @Serializable private class Page<T>(val result: Result<T>)
    @Serializable private class Result<T>(val records: List<T>)
    @Suppress("PropertyName")
    @Serializable private class FoodRow(
        val Code: JsonPrimitive, val smlmitzrach: JsonPrimitive? = null, val shmmitzrach: JsonPrimitive? = null, val english_name: JsonPrimitive? = null,
        val food_energy: JsonPrimitive? = null, val protein: JsonPrimitive? = null, val carbohydrates: JsonPrimitive? = null, val total_fat: JsonPrimitive? = null,
    )
    @Serializable private class WeightRow(val mmitzrach: JsonPrimitive, val mida: JsonPrimitive, val mishkal: JsonPrimitive? = null)

    /** The ministry's measures by their number, in the order people are most likely to count in. */
    private object Units {
        private val names = listOf(
            100 to "piece", 103 to "piece, medium", 1226 to "pita", 1227 to "homemade pita", 1224 to "roll", 500 to "slice", 502 to "slice, medium",
            1219 to "bar", 600 to "tub", 1104 to "can", 1100 to "bottle", 905 to "single pack", 200 to "cup", 201 to "measuring cup", 202 to "mug",
            300 to "tablespoon", 400 to "teaspoon", 800 to "serving", 802 to "serving, medium", 102 to "piece, small", 104 to "piece, large",
            101 to "piece, very small", 105 to "piece, very large", 501 to "slice, thin", 503 to "slice, thick", 205 to "cup, cubed", 206 to "cup, sliced",
            207 to "cup, chopped", 208 to "cup, mashed", 204 to "wine glass", 209 to "small wine glass", 203 to "soup mug", 308 to "scoop", 301 to "level tablespoon",
            302 to "heaped tablespoon", 304 to "ice cream scoop", 305 to "small ladle", 307 to "large ladle", 401 to "level teaspoon", 402 to "heaped teaspoon",
            602 to "tub, small", 603 to "tub, medium", 604 to "tub, large", 601 to "tub, very small", 605 to "split tub", 801 to "serving, small", 803 to "serving, large",
            1229 to "fillet, small", 1230 to "fillet, medium", 1231 to "fillet, large", 1205 to "wedge", 1206 to "triangle", 1207 to "square", 1208 to "finger",
            1204 to "ball", 1209 to "roll-up", 1210 to "tablet", 1203 to "leaf", 1201 to "stalk", 1202 to "stick", 1213 to "stick, thick", 1214 to "stick, thin",
            1211 to "clove", 1212 to "floret", 1215 to "head", 1216 to "drop", 1217 to "cob", 1218 to "handful", 1220 to "bar, mini", 1221 to "bar, small",
            1222 to "bar, medium", 1223 to "bar, large", 1225 to "candy", 1228 to "small bunch", 1232 to "small, no bone", 1233 to "medium, no bone", 1234 to "large, no bone",
            1235 to "small, whole", 1236 to "medium, whole", 1237 to "large, whole", 900 to "pack", 901 to "package", 902 to "packet", 903 to "bag", 904 to "carton",
            906 to "box", 907 to "tube", 908 to "jar", 909 to "carton, small", 910 to "carton, large", 911 to "bag, small", 912 to "pack, large", 106 to "pouch, small",
            107 to "pouch, medium", 1101 to "bottle, small", 1102 to "bottle, medium", 1103 to "bottle, large", 1105 to "can, small", 1106 to "can, large",
            1001 to "plate, small", 1002 to "plate, medium", 1003 to "plate, large", 1004 to "soup plate", 1005 to "soup bowl", 1006 to "small bowl", 1007 to "paper bowl",
        )
        private val at = names.withIndex().associate { (i, unit) -> unit.first.toString() to (i to unit.second) }
        fun order(id: String): Int? = at[id]?.first
        fun name(id: String): String? = at[id]?.second
    }
}
