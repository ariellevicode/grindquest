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
}
