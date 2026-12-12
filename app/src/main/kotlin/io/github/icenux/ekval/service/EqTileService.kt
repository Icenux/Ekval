package io.github.icenux.ekval.service

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.media.audiofx.AudioEffect
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import io.github.icenux.ekval.MainActivity
import io.github.icenux.ekval.R
import io.github.icenux.ekval.app
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * The quick settings tile: the main switch of the effect. Its state comes from the stored
 * settings, so it is right after a restart too.
 */
class EqTileService : TileService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var listening: Job? = null

    override fun onStartListening() {
        super.onStartListening()
        listening?.cancel()
        listening = scope.launch { app.settings.settings.collect { show(it.enabled) } }
    }

    override fun onStopListening() {
        listening?.cancel()
        listening = null
        super.onStopListening()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    override fun onClick() {
        super.onClick()
        if (!isSupported()) {
            openApp()
            return
        }
        // The stored switch decides, not the tile: a tap can arrive before the tile showed a state.
        app.scope.launch {
            val turnOn = !app.settings.settings.first().enabled
            show(turnOn)
            app.settings.update { it.copy(enabled = turnOn) }
            if (turnOn) {
                OffNotification.cancel(this@EqTileService)
                if (!EqService.start(this@EqTileService)) openApp()
            }
        }
    }

    private fun show(enabled: Boolean) {
        val tile = qsTile ?: return
        val supported = isSupported()
        tile.state = when {
            !supported -> Tile.STATE_UNAVAILABLE
            enabled -> Tile.STATE_ACTIVE
            else -> Tile.STATE_INACTIVE
        }
        tile.label = getString(R.string.tile_label)
        tile.subtitle = getString(
            when {
                !supported -> R.string.tile_unsupported
                enabled -> R.string.tile_on
                else -> R.string.tile_off
            }
        )
        tile.icon = Icon.createWithResource(this, R.drawable.ic_notification)
        tile.updateTile()
    }

    /** Opens the app, for when the system does not let the tile start the service. */
    // Android 13 has only the Intent overload; the PendingIntent one arrived in Android 14.
    @SuppressLint("StartActivityAndCollapseDeprecated")
    private fun openApp() {
        val intent = Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startActivityAndCollapse(
                PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE)
            )
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }

    companion object {
        /** Whether the device has the effect the engine is built on. */
        fun isSupported(): Boolean = AudioEffect.queryEffects().orEmpty().any {
            it.type == AudioEffect.EFFECT_TYPE_DYNAMICS_PROCESSING
        }

        fun component(context: Context) = ComponentName(context, EqTileService::class.java)

        /** Asks the system to refresh the tile, for changes made elsewhere. */
        fun refresh(context: Context) {
            requestListeningState(context, component(context))
        }
    }
}
