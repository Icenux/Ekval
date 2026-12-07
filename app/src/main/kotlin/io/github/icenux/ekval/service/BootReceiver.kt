package io.github.icenux.ekval.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.github.icenux.ekval.app
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Brings the effect back after the phone restarts, if it was on and the user wants that. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val pending = goAsync()
        val app = context.app
        app.scope.launch {
            try {
                val settings = app.settings.settings.first()
                if (settings.enabled && settings.startOnBoot) EqService.start(app)
            } finally {
                pending.finish()
            }
        }
    }
}
