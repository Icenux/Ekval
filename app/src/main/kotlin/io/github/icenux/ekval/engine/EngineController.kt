package io.github.icenux.ekval.engine

import io.github.icenux.ekval.audio.dsp.EngineSpec
import io.github.icenux.ekval.audio.dsp.composeEngineConfig
import io.github.icenux.ekval.audio.engine.AudioBackend
import io.github.icenux.ekval.audio.engine.GLOBAL_SESSION
import io.github.icenux.ekval.data.model.AttachMode
import io.github.icenux.ekval.data.model.OutputDevice
import io.github.icenux.ekval.data.model.Settings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * Connects what the user set with what plays: whenever the settings, the output or the playing
 * sessions change, the audio backend gets a new configuration and a new set of sessions.
 */
class EngineController(
    private val settings: Flow<Settings>,
    private val output: Flow<OutputDevice>,
    private val announcedSessions: Flow<Set<Int>>,
    private val serviceRunning: Flow<Boolean>,
    private val sampleRate: () -> Int,
    private val backend: AudioBackend
) {
    private data class Wanted(
        val settings: Settings,
        val output: OutputDevice,
        val sessions: Set<Int>,
        val running: Boolean
    )

    fun start(scope: CoroutineScope): Job = scope.launch {
        combine(settings, output, announcedSessions, serviceRunning, ::Wanted).collect(::apply)
    }

    private fun apply(wanted: Wanted) {
        val current = wanted.settings
        val active = current.enabled && wanted.running
        val spec = EngineSpec(sampleRate = sampleRate(), frameDurationMs = current.resolution.frameDurationMs)
        backend.update(composeEngineConfig(current.profileFor(wanted.output), spec), active)
        backend.setSessions(
            when {
                // Without the service the effects would be dropped by the system at any moment.
                !active -> emptySet()

                current.attachMode == AttachMode.GLOBAL -> setOf(GLOBAL_SESSION)

                else -> wanted.sessions
            }
        )
    }
}
