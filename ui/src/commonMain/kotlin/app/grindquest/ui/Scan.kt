package app.grindquest.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import app.grindquest.core.Look

/** What can be said and pressed while the camera looks for a barcode. */
class ScanSheet(
    /** False once the camera was refused. */
    val allowed: Boolean,
    /** Null on a phone without a light. */
    val light: Boolean?,
    val setLight: (Boolean) -> Unit,
    val openSettings: () -> Unit,
    val close: () -> Unit,
)

/** The camera's picture with a frame to hold the barcode in, and the look's own buttons under it. */
@Composable
fun ScanScreen(look: Look, sheet: ScanSheet, bars: Bars, camera: @Composable () -> Unit) {
    val theme = themeOf(look)
    Column(Modifier.fillMaxSize().background(theme.ground)) {
        Box(Modifier.weight(1f).fillMaxWidth().clipToBounds().background(Color.Black).drawWithContent {
            drawContent()
            if (sheet.allowed) frame()
        }) { camera() }
        Scaled { Column(Modifier.padding(start = 12.dp, end = 12.dp, bottom = bars.bottom + 12.dp)) { theme.Scan(sheet) } }
    }
}

/** Darkens all but the middle, which gets four corners. */
private fun DrawScope.frame() {
    val width = minOf(size.width - 64.dp.toPx(), 340.dp.toPx())
    val hole = Rect(Offset((size.width - width) / 2, (size.height - width * 0.55f) / 2), Size(width, width * 0.55f))
    drawPath(Path().apply {
        fillType = PathFillType.EvenOdd
        addRect(Rect(Offset.Zero, size))
        addRect(hole)
    }, Color(0x8C000000))
    val arm = 30.dp.toPx()
    drawPath(Path().apply {
        for ((x, dx) in listOf(hole.left to arm, hole.right to -arm)) for ((y, dy) in listOf(hole.top to arm, hole.bottom to -arm)) {
            moveTo(x + dx, y); lineTo(x, y); lineTo(x, y + dy)
        }
    }, Color.White, style = Stroke(4.dp.toPx()))
}

@Composable
internal fun ScanRows(kit: Kit, sheet: ScanSheet) = kit.Group(if (sheet.allowed) "Hold a barcode in the frame" else "The camera is off") {
    kit.Note(if (sheet.allowed) "It's read by itself. The picture stays on this phone." else "This app may not use the camera. You can allow it in the phone's settings, or type the barcode's number in the search field.")
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (!sheet.allowed) kit.Button("Settings", true, Modifier.weight(1f), sheet.openSettings)
        else sheet.light?.let { on -> kit.Button(if (on) "Light off" else "Light on", on, Modifier.weight(1f)) { sheet.setLight(!on) } }
        kit.Button("Cancel", false, Modifier.weight(1f), sheet.close)
    }
}
