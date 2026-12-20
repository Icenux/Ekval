package io.github.icenux.ekval.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.audiofx.AudioEffect
import io.github.icenux.ekval.app

/** Records the audio sessions players announce, so the effect can be attached to them. */
class SessionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val session = intent.getIntExtra(AudioEffect.EXTRA_AUDIO_SESSION, AudioEffect.ERROR)
        val sender = intent.getStringExtra(AudioEffect.EXTRA_PACKAGE_NAME)
        val registry = context.app.sessions
        when (intent.action) {
            AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION -> {
                registry.opened(session, sender)
                // The log never names the apps that play.
                context.app.log.add("session $session opened")
            }

            AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION -> {
                registry.closed(session)
                context.app.log.add("session $session closed")
            }
        }
    }

    companion object {
        fun filter() = IntentFilter().apply {
            addAction(AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION)
            addAction(AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION)
        }
    }
}
