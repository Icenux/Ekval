package io.github.icenux.ekval.service

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.github.icenux.ekval.app
import kotlinx.coroutines.launch

/** Turns the effect off from the notification. */
class SwitchReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_TURN_OFF) return
        val pending = goAsync()
        val app = context.app
        app.scope.launch {
            try {
                app.settings.update { it.copy(enabled = false) }
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_TURN_OFF = "io.github.icenux.ekval.action.TURN_OFF"

        fun turnOffIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, SwitchReceiver::class.java).setAction(ACTION_TURN_OFF),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
