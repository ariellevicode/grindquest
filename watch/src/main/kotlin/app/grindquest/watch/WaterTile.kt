package app.grindquest.watch

import android.content.Context
import androidx.compose.ui.graphics.toArgb
import androidx.concurrent.futures.CallbackToFutureAdapter
import androidx.wear.protolayout.ActionBuilders
import androidx.wear.protolayout.ColorBuilders.argb
import androidx.wear.protolayout.DimensionBuilders.degrees
import androidx.wear.protolayout.DimensionBuilders.dp
import androidx.wear.protolayout.DimensionBuilders.expand
import androidx.wear.protolayout.DimensionBuilders.sp
import androidx.wear.protolayout.LayoutElementBuilders.ARC_ANCHOR_START
import androidx.wear.protolayout.LayoutElementBuilders.Arc
import androidx.wear.protolayout.LayoutElementBuilders.ArcLine
import androidx.wear.protolayout.LayoutElementBuilders.Box
import androidx.wear.protolayout.LayoutElementBuilders.Column
import androidx.wear.protolayout.LayoutElementBuilders.FONT_WEIGHT_BOLD
import androidx.wear.protolayout.LayoutElementBuilders.FONT_WEIGHT_NORMAL
import androidx.wear.protolayout.LayoutElementBuilders.FontStyle
import androidx.wear.protolayout.LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER
import androidx.wear.protolayout.LayoutElementBuilders.Image
import androidx.wear.protolayout.LayoutElementBuilders.LayoutElement
import androidx.wear.protolayout.LayoutElementBuilders.Spacer
import androidx.wear.protolayout.LayoutElementBuilders.Text
import androidx.wear.protolayout.LayoutElementBuilders.VERTICAL_ALIGN_CENTER
import androidx.wear.protolayout.ModifiersBuilders.Background
import androidx.wear.protolayout.ModifiersBuilders.Clickable
import androidx.wear.protolayout.ModifiersBuilders.Corner
import androidx.wear.protolayout.ModifiersBuilders.Modifiers
import androidx.wear.protolayout.ModifiersBuilders.Padding
import androidx.wear.protolayout.ModifiersBuilders.Semantics
import androidx.wear.protolayout.ResourceBuilders
import androidx.wear.protolayout.TimelineBuilders.Timeline
import androidx.wear.tiles.RequestBuilders
import androidx.wear.tiles.TileBuilders.Tile
import androidx.wear.tiles.TileService
import app.grindquest.common.grind
import app.grindquest.core.Look
import app.grindquest.core.Today
import app.grindquest.ui.themeOf
import com.google.common.util.concurrent.ListenableFuture

/** One tap logs a glass. Tiles use the system's font, so only the accent and icon follow the look. */
class WaterTile : TileService() {
    private val taps by lazy { getSharedPreferences("tile", Context.MODE_PRIVATE) }

    override fun onTileRequest(request: RequestBuilders.TileRequest): ListenableFuture<Tile> {
        // The system can repeat the last tap on a later request, so every drawn button counts once.
        val tapped = request.currentState.lastClickableId
        val waiting = taps.getString(BUTTON, null)
        if (tapped.startsWith(DRINK) && tapped == waiting) {
            taps.edit().remove(BUTTON).commit()
            grind.quest.drink()
        }
        val button = taps.getString(BUTTON, null) ?: "$DRINK${System.currentTimeMillis()}".also {
            taps.edit().putString(BUTTON, it).commit()
        }
        val tile = Tile.Builder()
            .setResourcesVersion(RESOURCES)
            .setFreshnessIntervalMillis(15 * 60_000)
            .setTileTimeline(Timeline.fromLayoutElement(layout(grind.quest.today(), button)))
            .build()
        return now(tile)
    }

    override fun onTileResourcesRequest(request: RequestBuilders.ResourcesRequest): ListenableFuture<ResourceBuilders.Resources> {
        val resources = ResourceBuilders.Resources.Builder().setVersion(RESOURCES)
        for ((id, drawable) in listOf(DROP to R.drawable.ic_drop, PIXEL_DROP to R.drawable.ic_drop_pixel)) {
            resources.addIdToImageMapping(
                id,
                ResourceBuilders.ImageResource.Builder()
                    .setAndroidResourceByResId(ResourceBuilders.AndroidImageResourceByResId.Builder().setResourceId(drawable).build())
                    .build(),
            )
        }
        return now(resources.build())
    }

    private fun layout(today: Today, button: String): LayoutElement {
        val accent = themeOf(today.look).accent.toArgb()
        val onAccent = if (today.look == Look.Trail) WHITE else BLACK
        val water = today.water
        val column = Column.Builder()
            .setHorizontalAlignment(HORIZONTAL_ALIGN_CENTER)
            .addContent(
                Image.Builder()
                    .setResourceId(if (today.look == Look.Trail) PIXEL_DROP else DROP)
                    .setWidth(dp(24f)).setHeight(dp(24f))
                    .build(),
            )
            .addContent(text("${water.amount} L", 32f, WHITE, bold = true))
            .addContent(text(if (water.done) "goal reached" else "of ${water.goal} L", 14f, GREY))
            .addContent(Spacer.Builder().setHeight(dp(8f)).build())
            .addContent(
                Box.Builder()
                    .setHeight(dp(52f)).setWidth(dp(116f))
                    .setHorizontalAlignment(HORIZONTAL_ALIGN_CENTER)
                    .setVerticalAlignment(VERTICAL_ALIGN_CENTER)
                    .setModifiers(
                        Modifiers.Builder()
                            .setBackground(Background.Builder().setColor(argb(accent)).setCorner(Corner.Builder().setRadius(dp(26f)).build()).build())
                            .setClickable(Clickable.Builder().setId(button).setOnClick(ActionBuilders.LoadAction.Builder().build()).build())
                            .setSemantics(Semantics.Builder().setContentDescription("Log ${water.glassMl} ml").build())
                            .build(),
                    )
                    .addContent(text(water.add, 18f, onAccent, bold = true))
                    .build(),
            )
            .build()
        val open = Clickable.Builder().setId("open").setOnClick(
            ActionBuilders.LaunchAction.Builder().setAndroidActivity(
                ActionBuilders.AndroidActivity.Builder().setPackageName(packageName).setClassName(MainActivity::class.java.name).build(),
            ).build(),
        ).build()
        return Box.Builder()
            .setWidth(expand()).setHeight(expand())
            .setHorizontalAlignment(HORIZONTAL_ALIGN_CENTER)
            .setVerticalAlignment(VERTICAL_ALIGN_CENTER)
            .setModifiers(
                Modifiers.Builder()
                    .setClickable(open)
                    .setPadding(Padding.Builder().setAll(dp(4f)).build())
                    .setBackground(Background.Builder().setColor(argb(BLACK)).build())
                    .build(),
            )
            .addContent(ring(360f, TRACK))
            .apply { if (water.fraction > 0f) addContent(ring(360f * water.fraction, accent)) }
            .addContent(column)
            .build()
    }

    private fun ring(length: Float, color: Int): LayoutElement = Arc.Builder()
        .setAnchorAngle(degrees(0f))
        .setAnchorType(ARC_ANCHOR_START)
        .addContent(ArcLine.Builder().setLength(degrees(length)).setThickness(dp(6f)).setColor(argb(color)).build())
        .build()

    private fun text(text: String, size: Float, color: Int, bold: Boolean = false): LayoutElement = Text.Builder()
        .setText(text)
        .setMaxLines(1)
        .setFontStyle(
            FontStyle.Builder().setSize(sp(size)).setColor(argb(color)).setWeight(if (bold) FONT_WEIGHT_BOLD else FONT_WEIGHT_NORMAL).build(),
        )
        .build()

    private fun <T : Any> now(value: T): ListenableFuture<T> = CallbackToFutureAdapter.getFuture { it.set(value); "tile" }

    private companion object {
        const val RESOURCES = "1"
        const val BUTTON = "button"
        const val DRINK = "drink:"
        const val DROP = "drop"
        const val PIXEL_DROP = "pixel_drop"
        const val WHITE = 0xffffffff.toInt()
        const val BLACK = 0xff000000.toInt()
        const val GREY = 0xffc4c9d4.toInt()
        const val TRACK = 0xff2e333d.toInt()
    }
}
