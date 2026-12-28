package app.grindquest.watch

import androidx.wear.tiles.TileService
import app.grindquest.common.GrindApp

class WatchApplication : GrindApp() {
    override val screen = MainActivity::class.java
    override val icon = R.drawable.ic_small

    override fun ready() {
        quest.onChange { TileService.getUpdater(this).requestUpdate(WaterTile::class.java) }
    }
}
