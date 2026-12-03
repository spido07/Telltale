package app.veyl.work

import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import app.veyl.ui.CheckLinkActivity

/** Quick Settings tile "Check copied link": one tap checks the clipboard (read only after the check screen opens). */
class LinkTileService : TileService() {
    override fun onStartListening() {
        qsTile?.apply { state = Tile.STATE_INACTIVE; subtitle = "Offline"; updateTile() }
    }

    override fun onClick() {
        val i = Intent(this, CheckLinkActivity::class.java).setAction(CheckLinkActivity.ACTION_CHECK_CLIPBOARD)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= 34) {
            startActivityAndCollapse(PendingIntent.getActivity(this, 1, i, PendingIntent.FLAG_IMMUTABLE))
        } else {
            @Suppress("DEPRECATION") startActivityAndCollapse(i)
        }
    }
}
