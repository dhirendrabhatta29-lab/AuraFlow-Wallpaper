package dev.dhire.auraflow.qs

import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import dev.dhire.auraflow.AuraFlowApp
import dev.dhire.auraflow.domain.model.QsTileAction
import dev.dhire.auraflow.domain.model.WallpaperStyle

class AuraFlowTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        syncTileVisuals()
    }

    override fun onClick() {
        super.onClick()
        val app = AuraFlowApp.from(applicationContext)
        val cur = app.settingsRepository.settings.value

        when (cur.qsTileAction) {
            QsTileAction.CYCLE_STYLE -> {
                val all = WallpaperStyle.entries
                val next = all[(all.indexOf(cur.style) + 1) % all.size]
                app.settingsRepository.update { it.copy(style = next) }
            }
            QsTileAction.TOGGLE_LYRICS -> {
                app.settingsRepository.update { it.copy(enableLockscreenLyrics = !it.enableLockscreenLyrics) }
            }
            QsTileAction.TOGGLE_PAUSE_BLUR -> {
                app.settingsRepository.update { it.copy(forceCalmBlur = !it.forceCalmBlur) }
            }
        }
        syncTileVisuals()
    }

    private fun syncTileVisuals() {
        val tile = qsTile ?: return
        val settings = AuraFlowApp.from(applicationContext).settingsRepository.settings.value

        when (settings.qsTileAction) {
            QsTileAction.CYCLE_STYLE -> {
                tile.state = Tile.STATE_ACTIVE
                tile.label = "AuraFlow"
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = settings.style.label
                }
            }
            QsTileAction.TOGGLE_LYRICS -> {
                tile.state = if (settings.enableLockscreenLyrics) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
                tile.label = "Lock Lyrics"
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = if (settings.enableLockscreenLyrics) "On" else "Off"
                }
            }
            QsTileAction.TOGGLE_PAUSE_BLUR -> {
                tile.state = if (settings.forceCalmBlur) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
                tile.label = "Calm Blur"
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = if (settings.forceCalmBlur) "Blurred" else "Live"
                }
            }
        }
        tile.updateTile()
    }
}
