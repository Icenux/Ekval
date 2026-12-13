package io.github.icenux.ekval.audio.output

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Follows the media volume in percent of its range. Android has no public callback for it, so
 * the system's volume broadcast and the stored volume settings both trigger a new reading;
 * neither needs a permission.
 */
class VolumeMonitor(context: Context) {
    private val audioManager = context.getSystemService(AudioManager::class.java)
    private val mutablePercent = MutableStateFlow(read())
    val percent: StateFlow<Int> = mutablePercent.asStateFlow()

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) = refresh()
    }
    private val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) = refresh()
    }

    init {
        context.registerReceiver(receiver, IntentFilter(VOLUME_CHANGED), Context.RECEIVER_NOT_EXPORTED)
        context.contentResolver.registerContentObserver(Settings.System.CONTENT_URI, true, observer)
    }

    fun refresh() {
        mutablePercent.value = read()
    }

    private fun read(): Int {
        val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        return audioManager.getStreamVolume(AudioManager.STREAM_MUSIC) * PERCENT / max
    }

    private companion object {
        const val PERCENT = 100
        const val VOLUME_CHANGED = "android.media.VOLUME_CHANGED_ACTION"
    }
}
