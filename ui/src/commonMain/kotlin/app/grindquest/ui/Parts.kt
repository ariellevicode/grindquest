package app.grindquest.ui

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.grindquest.core.Look
import app.grindquest.core.SleepState
import app.grindquest.core.Text

/** True when the system asks for no motion. Every movement then becomes an instant change. */
val LocalStill = staticCompositionLocalOf { false }

internal val DAYS = listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")

@Composable
internal fun moving(target: Float, spec: AnimationSpec<Float>): Float {
    val value by animateFloatAsState(target, if (LocalStill.current) snap() else spec)
    return value
}

internal fun Modifier.check(on: Boolean, label: String, set: (Boolean) -> Unit) = composed {
    toggleable(on, remember { MutableInteractionSource() }, null, role = Role.Checkbox, onValueChange = set)
        .semantics { contentDescription = label }
}

/** Draws an SVG path written in design units, with its origin at [x], [y]. */
internal class Mark(data: String) {
    private val path: Path = PathParser().parsePathString(data).toPath()

    fun DrawScope.draw(x: Float, y: Float, scale: Float, color: Color, stroke: Float? = null, cap: StrokeCap = StrokeCap.Round) {
        withTransform({
            translate(x, y)
            scale(scale, scale, Offset.Zero)
        }) {
            drawPath(path, color, style = if (stroke == null) Fill else Stroke(stroke / scale * density, cap = cap, join = StrokeJoin.Round))
        }
    }
}

internal val Tick = Mark("M0 .5L.35 .85L1 .05")
internal val Drop = Mark("M0 -1C.35 -.45 .72 -.1 .72 .3A.72 .72 0 0 1 -.72 .3C-.72 -.1 -.35 -.45 0 -1Z")

/** The last seven nights as standing bars with the hours under them. */
@Composable
internal fun NightBars(
    sleep: SleepState,
    height: Dp,
    bar: Color,
    latest: Color,
    goalLine: Color,
    text: TextStyle,
    modifier: Modifier = Modifier,
    barWidth: Float = 0.62f,
    step: Dp = 0.dp,
) {
    val top = maxOf(sleep.goalMin, sleep.nights.maxOfOrNull { it.second?.asleepMin ?: 0 } ?: 0)
    Column(modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().height(height).drawBehind {
                val y = size.height * (1 - sleep.goalMin / top.toFloat())
                drawRect(goalLine, Offset(0f, y), Size(size.width, maxOf(2.dp, step / 2).toPx()))
            },
        ) {
            sleep.nights.forEachIndexed { i, (_, night) ->
                Box(Modifier.weight(1f).fillMaxHeight().drawBehind {
                    val share = (night?.asleepMin ?: 0) / top.toFloat()
                    val tall = (size.height * share).let { h -> if (step > 0.dp) (h / step.toPx()).toInt() * step.toPx() else h }
                    drawRect(
                        if (i == sleep.nights.lastIndex) latest else bar,
                        Offset(size.width * (1 - barWidth) / 2, size.height - tall),
                        Size(size.width * barWidth, tall),
                    )
                })
            }
        }
        listOf<(Int) -> String>(
            { sleep.nights[it].second?.let { n -> Text.hours(n.asleepMin) } ?: "–" },
            { sleep.nights[it].first.dayOfWeek.name.take(3).lowercase().replaceFirstChar(Char::uppercase) },
        ).forEach { label ->
            Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
                sleep.nights.indices.forEach { BasicText(label(it), Modifier.weight(1f), text.copy(textAlign = TextAlign.Center), maxLines = 1, softWrap = false) }
            }
        }
    }
}

/** The three looks, stacked on a phone and side by side on a wide screen. */
@Composable
internal fun LookList(
    state: AppState,
    pick: (Look) -> Unit,
    title: TextStyle,
    note: TextStyle,
    frame: @Composable (selected: Boolean, content: @Composable () -> Unit) -> Unit,
) {
    @Composable
    fun Words(look: Look, on: Boolean) {
        BasicText(look.title, style = title)
        BasicText(look.line, Modifier.padding(top = 2.dp), note)
        BasicText(if (on) "In use" else "Tap to use", Modifier.padding(top = 8.dp), if (on) title.copy(fontSize = note.fontSize) else note)
    }

    @Composable
    fun Modifier.choice(look: Look) = selectable(
        look == state.today.look, remember { MutableInteractionSource() }, null, role = Role.RadioButton,
    ) { pick(look) }

    BoxWithConstraints(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        if (maxWidth < 440.dp) Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Look.entries.forEach { look ->
                val on = look == state.today.look
                Row(Modifier.fillMaxWidth().choice(look)) {
                    Box(Modifier.width(148.dp)) { frame(on) { LookPreview(look, state, Modifier.fillMaxWidth().aspectRatio(0.56f)) } }
                    Column(Modifier.padding(start = 16.dp, top = 8.dp)) { Words(look, on) }
                }
            }
        } else Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Look.entries.forEach { look ->
                val on = look == state.today.look
                Column(Modifier.weight(1f).choice(look)) {
                    frame(on) { LookPreview(look, state, Modifier.fillMaxWidth().aspectRatio(0.56f)) }
                    Spacer(Modifier.height(8.dp))
                    Words(look, on)
                }
            }
        }
    }
}

@Composable
internal fun TextInput(hint: String, style: TextStyle, hintColor: Color, modifier: Modifier, submit: (String) -> Unit, button: @Composable (press: () -> Unit) -> Unit) {
    var typed by rememberSaveable { mutableStateOf("") }
    fun done() {
        if (typed.isNotBlank()) submit(typed)
        typed = ""
    }
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        BasicTextField(
            typed, { typed = it.take(40) }, modifier.weight(1f).heightIn(min = 48.dp).semantics { contentDescription = hint },
            textStyle = style, singleLine = true, cursorBrush = SolidColor(style.color),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { done() }),
        ) { field ->
            Box(Modifier.padding(horizontal = 12.dp), contentAlignment = Alignment.CenterStart) {
                if (typed.isEmpty()) BasicText(hint, style = style.copy(color = hintColor), maxLines = 1)
                field()
            }
        }
        Spacer(Modifier.width(8.dp))
        button(::done)
    }
}

/** A line of text that can be changed in place. */
@Composable
internal fun TextLine(value: String, hint: String, style: TextStyle, hintColor: Color, modifier: Modifier, set: (String) -> Unit) = BasicTextField(
    value, set, modifier.fillMaxWidth().heightIn(min = 48.dp).semantics { contentDescription = hint },
    textStyle = style, singleLine = true, cursorBrush = SolidColor(style.color), keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
) { field ->
    Box(Modifier.padding(horizontal = 12.dp), contentAlignment = Alignment.CenterStart) {
        if (value.isEmpty()) BasicText(hint, style = style.copy(color = hintColor), maxLines = 1)
        field()
    }
}

/** The watch's last page: two numbers over a list of supplements, on a 260-unit circle. */
@Composable
internal fun WatchPage(numbers: @Composable () -> Unit, rows: @Composable () -> Unit) {
    Column(Modifier.size(260.dp).verticalScroll(rememberScrollState())) {
        Box(Modifier.fillMaxWidth().height(132.dp)) { numbers() }
        rows()
        Spacer(Modifier.height(48.dp))
    }
}

/** Settings and sleep pages scroll; the PC lays the same rows out in two columns. */
@Composable
internal fun Page(padding: Dp, bottom: Dp = 24.dp, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = padding)) {
        content()
        Spacer(Modifier.height(bottom))
    }
}

/** Taller than it needs to be when there is room, scrolling when there isn't. */
@Composable
internal fun Tall(content: @Composable (room: Dp) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val room = maxHeight
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) { content(room) }
    }
}
