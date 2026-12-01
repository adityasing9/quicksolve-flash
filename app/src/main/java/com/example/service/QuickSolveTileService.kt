package com.example.service

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.example.MainActivity
import com.example.ProjectionConsentActivity
import com.example.R
import com.example.data.QuickSolveStateHolder

/**
 * Android Quick Settings Tile that arms the capture engine or immediately triggers a
 * zero-delay center snap from the notification shade.
 */
class QuickSolveTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        syncTileState()
    }

    override fun onClick() {
        super.onClick()
        val isRunning = QuickSolveStateHolder.state.value.isServiceRunning

        val launchIntent = when {
            !Settings.canDrawOverlays(this) -> {
                Intent(this, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                }
            }

            isRunning -> {
                ProjectionConsentActivity.createInstantSnapIntent(this)
            }

            else -> {
                ProjectionConsentActivity.createConsentIntent(this)
            }
        }

        launchAndCollapseShade(launchIntent)
        syncTileState()
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    private fun launchAndCollapseShade(intent: Intent) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pendingIntent = PendingIntent.getActivity(
                this,
                REQUEST_CODE_TILE_LAUNCH,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            startActivityAndCollapse(pendingIntent)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }

    private fun syncTileState() {
        val tile = qsTile ?: return
        val isRunning = QuickSolveStateHolder.state.value.isServiceRunning
        tile.state = if (isRunning) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = getString(R.string.tile_label)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = getString(
                if (isRunning) R.string.tile_subtitle_ready else R.string.tile_subtitle_off,
            )
        }
        tile.updateTile()
    }

    companion object {
        private const val REQUEST_CODE_TILE_LAUNCH = 7102

        fun requestRefresh(context: Context) {
            try {
                requestListeningState(
                    context,
                    ComponentName(context, QuickSolveTileService::class.java),
                )
            } catch (_: Exception) {
                // Tile not yet added to user's Quick Settings shade.
            }
        }
    }
}
