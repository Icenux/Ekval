package io.github.icenux.ekval.service

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.github.icenux.ekval.app
import kotlinx.coroutines.launch

/** Turns the effect off and on again from the notifications. */
class SwitchReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val turnOn = when (intent.action) {
            ACTION_TURN_OFF -> false
            ACTION_TURN_ON -> true
            else -> return
        }
        val pending = goAsync()
        val app = context.app
        app.scope.launch {
            try {
                app.settings.update { it.copy(enabled = turnOn) }
                if (turnOn) {
                    OffNotification.cancel(app)
                    EqService.start(app)
                } else {
                    OffNotification.show(app)
                }
                EqTileService.refresh(app)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_TURN_OFF = "io.github.icenux.ekval.action.TURN_OFF"
        const val ACTION_TURN_ON = "io.github.icenux.ekval.action.TURN_ON"

        fun turnOffIntent(context: Context): PendingIntent = broadcast(context, ACTION_TURN_OFF)

        fun turnOnIntent(context: Context): PendingIntent = broadcast(context, ACTION_TURN_ON)

        private fun broadcast(context: Context, action: String): PendingIntent = PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, SwitchReceiver::class.java).setAction(action),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
