package app.grindquest.watch

import androidx.wear.tiles.TileService
import app.grindquest.common.GrindApp

class WatchApplication : GrindApp() {
    override fun ready() {
        quest.onChange { TileService.getUpdater(this).requestUpdate(WaterTile::class.java) }
    }
}
