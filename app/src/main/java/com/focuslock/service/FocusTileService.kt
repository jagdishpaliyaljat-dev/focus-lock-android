package com.focuslock.service

import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.focuslock.service.blocking.BlockingStateStore
import com.focuslock.service.security.SecurityStateStore
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject

/**
 * Quick Settings Tile for 1-tap Deep Focus sessions (cycles 25m -> 50m -> 90m -> Off).
 * While active, blocks distracting apps across all enabled rules regardless of location.
 */
@AndroidEntryPoint
class FocusTileService : TileService() {

    @Inject lateinit var securityStateStore: SecurityStateStore
    @Inject lateinit var blockingStateStore: BlockingStateStore

    private val exceptionHandler = CoroutineExceptionHandler { _, throwable ->
        Timber.e(throwable, "Uncaught coroutine error in FocusTileService")
    }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate + exceptionHandler)

    override fun onStartListening() {
        super.onStartListening()
        updateTile()
    }

    override fun onClick() {
        super.onClick()
        scope.launch {
            runCatching {
                val prefs = blockingStateStore.focusModePrefs
                val remaining = prefs.quickFocusMinutesRemaining()
                val nextMinutes = when {
                    remaining <= 0 -> 25
                    remaining <= 26 -> 50
                    remaining <= 51 -> 90
                    else -> 0
                }
                if (nextMinutes > 0) {
                    securityStateStore.startQuickFocus(nextMinutes)
                    BlockingForegroundService.start(applicationContext)
                } else {
                    securityStateStore.stopQuickFocus()
                }
                blockingStateStore.refresh()
                updateTile(nextMinutes)
            }.onFailure { Timber.w(it, "FocusTileService click failed") }
        }
    }

    private fun updateTile(explicitMinutes: Int? = null) {
        runCatching {
            val tile = qsTile ?: return
            val minutes = explicitMinutes ?: blockingStateStore.focusModePrefs.quickFocusMinutesRemaining()
            val active = minutes > 0
            tile.state = if (active) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
            tile.label = "Focus Lock"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                tile.subtitle = if (active) "${minutes}m left" else "Tap to start"
            }
            tile.updateTile()
        }.onFailure { Timber.w(it, "FocusTileService updateTile failed") }
    }

    override fun onDestroy() {
        runCatching { scope.cancel() }
        super.onDestroy()
    }
}
