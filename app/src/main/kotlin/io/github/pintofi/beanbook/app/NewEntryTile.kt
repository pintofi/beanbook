package io.github.pintofi.beanbook.app

import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

/**
 * The Quick Settings tile that opens the entry form. It takes no input: the system binds it, and a tap sends the same
 * checked page name the launcher shortcut does, so a form already open is kept (see OpenRoute.kt).
 */
class NewEntryTile : TileService() {

    override fun onStartListening() {
        qsTile?.apply {
            state = Tile.STATE_INACTIVE
            updateTile()
        }
    }

    // On the lock screen, unlock first: the app shows a ledger, and nothing of it may appear over the keyguard.
    override fun onClick() {
        if (isLocked) unlockAndRun(::open) else open()
    }

    private fun open() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startActivityAndCollapse(OpenPage.pending(this, OpenPage.ADD))
        } else {
            // The Intent form is the only one before API 34; the PendingIntent form above replaces it from 34.
            @Suppress("DEPRECATION", "StartActivityAndCollapseDeprecated")
            startActivityAndCollapse(OpenPage.intent(this, OpenPage.ADD))
        }
    }
}
