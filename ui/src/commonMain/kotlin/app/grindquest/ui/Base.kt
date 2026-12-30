package app.grindquest.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.grindquest.core.FoodFinder
import app.grindquest.core.Goals
import app.grindquest.core.Look
import app.grindquest.core.Quest
import app.grindquest.core.Today

/** How a platform hands over the bundled fonts in `ui/assets/fonts`. */
fun interface FontSource {
    fun font(file: String, weight: FontWeight): Font
}

val LocalFonts = staticCompositionLocalOf<FontSource> { error("No fonts provided") }

/** The fonts of the look being drawn. Only the looks on screen get theirs loaded. */
@Composable
internal fun family(vararg files: Pair<String, FontWeight>): FontFamily {
    val source = LocalFonts.current
    return remember(source, files[0].first) { FontFamily(files.map { (file, weight) -> source.font(file, weight) }) }
}

enum class Tab { Home, Workout, Food, Sleep, Settings }

/** Everything a screen can ask for. Every look offers all of it. */
data class Actions(
    val drink: () -> Unit = {},
    val undo: () -> Unit = {},
    val toggle: (String) -> Unit = {},
    val setLook: (Look) -> Unit = {},
    val setGoals: (Goals) -> Unit = {},
    val addSupplement: (String) -> Unit = {},
    val removeSupplement: (String) -> Unit = {},
    val setReminders: (Boolean) -> Unit = {},
    /** Anything about routines and workouts, done to the [Quest] itself. */
    val gym: (Quest.() -> Unit) -> Unit = {},
    /** The same for what was eaten and what is saved to eat again. */
    val food: (Quest.() -> Unit) -> Unit = {},
    /** Reads a barcode with the camera, on a device that has one. */
    val scan: (() -> Unit)? = null,
    /** Goes to a [GymPage] or a [FoodPage]. */
    val open: (String) -> Unit = {},
)

/** A settings row only one platform has, like connecting Samsung Health or starting with Windows. */
sealed interface Extra {
    val title: String

    data class Switch(override val title: String, val on: Boolean, val set: (Boolean) -> Unit) : Extra
    data class Button(override val title: String, val note: String, val label: String?, val press: () -> Unit) : Extra
}

data class AppState(
    val today: Today,
    val tab: Tab = Tab.Home,
    /** Where the workout or the food tab is, a [GymPage] or a [FoodPage]. */
    val page: String = GymPage.HOME,
    val remindersOn: Boolean = true,
    val extras: List<Extra> = emptyList(),
    /** One sentence for a missing number, saying where it will come from on this device. */
    val stepsHint: String = "No steps yet",
    val sleepHint: String = "No sleep data yet",
    /** Said under the look picker once the choice really reaches other devices. */
    val lookNote: String? = null,
    val version: String = "",
    /** The food list and the barcodes. */
    val finder: FoodFinder? = null,
)

/** Space the system bars take, so a look can draw behind them. While someone is [typing] the keyboard is the bottom one, and the tabs make room for it. */
data class Bars(val top: Dp = 0.dp, val bottom: Dp = 0.dp, val typing: Boolean = false)

/** The layouts hold a little large text; past that they scale as a whole with the display size. */
@Composable
internal fun Scaled(factor: Float = 1f, content: @Composable () -> Unit) {
    val now = LocalDensity.current
    CompositionLocalProvider(
        LocalDensity provides Density(now.density * factor, now.fontScale.coerceIn(0.9f, 1.15f)),
        content = content,
    )
}

internal enum class Side { Start, Mid, End }

/**
 * Puts text where a drawing has it: [x] from the start, the middle or the end of the parent, with
 * its baseline at [y]. Takes no room itself, so the parent sets its own size.
 */
internal fun Modifier.baseline(x: Dp, y: Dp, side: Side = Side.Start) = layout { measurable, constraints ->
    val text = measurable.measure(Constraints(maxWidth = constraints.maxWidth))
    val base = text[FirstBaseline].takeIf { it != androidx.compose.ui.layout.AlignmentLine.Unspecified } ?: text.height
    val width = if (constraints.hasBoundedWidth) constraints.maxWidth else 0
    layout(0, 0) {
        val left = when (side) {
            Side.Start -> x.roundToPx()
            Side.Mid -> x.roundToPx() - text.width / 2
            Side.End -> width - x.roundToPx() - text.width
        }
        text.place(left, y.roundToPx() - base)
    }
}

@Composable
internal fun Put(
    text: String,
    x: Dp,
    y: Dp,
    style: TextStyle,
    side: Side = Side.Start,
    room: Dp = Dp.Unspecified,
) {
    val style = if (room == Dp.Unspecified) style else fitted(text, style, room)
    BasicText(text, Modifier.baseline(x, y, side), style, softWrap = false, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

/** The style, made smaller only when [text] would be wider than [room]. */
@Composable
internal fun fitted(text: String, style: TextStyle, room: Dp): TextStyle {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    return remember(text, style, room, density) {
        val width = measurer.measure(text, style, softWrap = false, maxLines = 1).size.width
        val limit = with(density) { room.toPx() }
        if (width <= limit) style
        else (limit / width).let { style.copy(fontSize = style.fontSize * it, letterSpacing = if (style.letterSpacing.isSp) style.letterSpacing * it else style.letterSpacing) }
    }
}

internal fun type(family: FontFamily, size: Number, weight: Int, color: Color, tight: Double = 0.0) = TextStyle(
    color = color,
    fontFamily = family,
    fontWeight = FontWeight(weight),
    fontSize = size.toFloat().sp,
    letterSpacing = if (tight == 0.0) androidx.compose.ui.unit.TextUnit.Unspecified else tight.sp,
)

/** A tap target without the system ripple; each look shows a press in its own way. */
internal fun Modifier.press(label: String? = null, role: Role = Role.Button, onClick: () -> Unit) = composed {
    clickable(remember { MutableInteractionSource() }, null, onClickLabel = label, role = role, onClick = onClick)
}

internal fun Modifier.pressable(source: MutableInteractionSource, onClick: () -> Unit) =
    clickable(source, null, role = Role.Button, onClick = onClick)

internal fun Modifier.tab(on: Boolean, onClick: () -> Unit) = composed {
    selectable(on, remember { MutableInteractionSource() }, null, role = Role.Tab, onClick = onClick)
}

@Composable
internal fun rememberPress(): Pair<MutableInteractionSource, Boolean> {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    return source to pressed
}
