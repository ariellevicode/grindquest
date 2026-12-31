package app.grindquest.core

import java.util.Locale
import kotlin.math.abs

/** Numbers and times, written the same way in every look. */
object Text {
    fun litres(ml: Int): String {
        val text = String.format(Locale.US, "%.2f", ml / 1000.0)
        return text.trimEnd('0').trimEnd('.').ifEmpty { "0" }
    }

    fun number(value: Int): String = String.format(Locale.US, "%,d", value)

    /** 7:42 */
    fun hours(minutes: Int): String = "${minutes / 60}:${(minutes % 60).toString().padStart(2, '0')}"

    /** 7 h 42 min */
    fun hoursLong(minutes: Int): String {
        val h = minutes / 60
        val m = minutes % 60
        return when {
            h == 0 -> "$m min"
            m == 0 -> "$h h"
            else -> "$h h $m min"
        }
    }

    /** 14:45, for a minute of the day */
    fun clock(minute: Int): String {
        val m = Math.floorMod(minute, DAY)
        return "${(m / 60).toString().padStart(2, '0')}:${(m % 60).toString().padStart(2, '0')}"
    }

    /** "48 min under 8:00", "at 8:00", "12 min over 8:00" */
    fun against(minutes: Int, goal: Int): String {
        val gap = minutes - goal
        return when {
            gap == 0 -> "right at ${hours(goal)}"
            gap < 0 -> "${hoursLong(abs(gap))} under ${hours(goal)}"
            else -> "${hoursLong(gap)} over ${hours(goal)}"
        }
    }

    /** 57.5 */
    fun kg(value: Double): String = String.format(Locale.US, "%.2f", value).trimEnd('0').trimEnd('.')

    /** "60 × 8", or "12 reps" when nothing was added to the body's own weight */
    fun set(kg: Double, reps: Int): String = if (kg == 0.0) "$reps reps" else "${kg(kg)} × $reps"

    fun sets(count: Int): String = if (count == 1) "1 set" else "$count sets"

    /** "slice" and "2 slices" */
    fun many(name: String, count: Double): String = when {
        count <= 1.0 -> name
        else -> name.split(", ", limit = 2).let { parts -> listOf(plural(parts[0])) + parts.drop(1) }.joinToString(", ")
    }

    private fun plural(word: String) = when {
        !word.last().isLetter() || word.last() !in 'a'..'z' -> word
        word.endsWith("ch") || word.endsWith("s") || word.endsWith("x") -> "${word}es"
        word.endsWith("leaf") -> word.dropLast(1) + "ves"
        word.endsWith("y") && word[word.length - 2] !in "aeiou" -> word.dropLast(1) + "ies"
        else -> "${word}s"
    }

    /** 1:24, or 1:02:09 past an hour. Counting down, a part of a second still counts as one. */
    fun timer(millis: Long, down: Boolean = false): String {
        val s = (if (down) millis + 999 else millis).coerceAtLeast(0) / 1000
        val rest = "${(s % 60).toString().padStart(2, '0')}"
        return if (s >= 3600) "${s / 3600}:${(s / 60 % 60).toString().padStart(2, '0')}:$rest" else "${s / 60}:$rest"
    }

    /** 24 December */
    fun date(date: java.time.LocalDate): String =
        "${date.dayOfMonth} ${date.month.name.lowercase().replaceFirstChar(Char::uppercase)}"

    /** 24 Dec */
    fun day(date: java.time.LocalDate): String =
        "${date.dayOfMonth} ${date.month.name.take(3).lowercase().replaceFirstChar(Char::uppercase)}"
}
