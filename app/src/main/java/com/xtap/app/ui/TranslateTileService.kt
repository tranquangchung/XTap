package com.xtap.app.ui

import android.app.PendingIntent
import android.content.Intent
import android.service.quicksettings.TileService

/**
 * Quick Settings tile.
 * Tap -> start translate (requests media projection via MainActivity).
 */
class TranslateTileService : TileService() {

    override fun onClick() {
        super.onClick()
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            putExtra(MainActivity.EXTRA_START_TRANSLATE, true)
        }
        // PendingIntent overload: the Intent overload is deprecated (lint
        // StartActivityAndCollapseDeprecated). FLAG_IMMUTABLE required 14+.
        val pending = PendingIntent.getActivity(
            this, 1001, intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        startActivityAndCollapse(pending)
    }
}
