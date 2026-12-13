package io.github.icenux.ekval.audio.engine

import io.github.icenux.ekval.audio.dsp.EngineConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** What happened to the effect on one audio session. */
enum class SessionStatus {
    /** The effect is attached and follows the configuration. */
    ATTACHED,

    /** The platform refused the effect; the backend keeps trying. */
    FAILED
}

/** The observable state of the audio engine. */
data class BackendState(
    val sessions: Map<Int, SessionStatus> = emptyMap(),
    /** The last error reported by the platform, for the diagnostics page. */
    val lastError: String? = null,
    /** Built-in effects the platform refused on some session although they are switched on. */
    val refusedBuiltIns: Set<BuiltInKind> = emptySet()
) {
    val attachedCount: Int get() = sessions.values.count { it == SessionStatus.ATTACHED }
    val hasFailure: Boolean get() = sessions.values.any { it == SessionStatus.FAILED }
}

/** The audio engine as the rest of the app sees it; it hides the concrete effect classes. */
interface AudioBackend {
    val state: StateFlow<BackendState>

    /** The configuration every attached session should play; [active] false passes audio through. */
    fun update(config: EngineConfig, active: Boolean)

    /** The audio sessions the effect should be attached to; replaces the previous set. */
    fun setSessions(sessions: Set<Int>)

    /** Detaches everything. The backend can be used again afterwards. */
    fun release()
}

/**
 * [AudioBackend] that owns one effect per session. All platform calls run one after another on
 * [scope]'s dispatcher. Creation is retried with a growing delay, because the platform refuses
 * the effect for a moment after the app is installed and whenever the audio server restarts.
 */
class EffectBackend(
    private val factory: EngineEffectFactory,
    private val scope: CoroutineScope,
    private val builtIns: BuiltInFactory? = null
) : AudioBackend {
    private val mutableState = MutableStateFlow(BackendState())
    override val state: StateFlow<BackendState> = mutableState.asStateFlow()

    private val lock = Any()
    private var wantedConfig: EngineConfig? = null
    private var wantedActive = false
    private var wantedSessions: Set<Int> = emptySet()

    private val wakeUp = Channel<Unit>(Channel.CONFLATED)
    private val engines = HashMap<Int, SessionEngine>()
    private val builtInSessions = HashMap<Int, BuiltInSession>()
    private val failures = HashMap<Int, Int>()
    private var lastError: String? = null
    private var retry: Job? = null

    init {
        scope.launch {
            for (ignored in wakeUp) reconcile()
        }
    }

    override fun update(config: EngineConfig, active: Boolean) {
        synchronized(lock) {
            wantedConfig = config
            wantedActive = active
        }
        wakeUp.trySend(Unit)
    }

    override fun setSessions(sessions: Set<Int>) {
        synchronized(lock) { wantedSessions = sessions.toSet() }
        wakeUp.trySend(Unit)
    }

    override fun release() {
        setSessions(emptySet())
    }

    private fun reconcile() {
        val config: EngineConfig?
        val active: Boolean
        val sessions: Set<Int>
        synchronized(lock) {
            config = wantedConfig
            active = wantedActive
            sessions = wantedSessions
        }
        (engines.keys - sessions).forEach { session ->
            engines.remove(session)?.release()
            failures.remove(session)
        }
        (builtInSessions.keys - sessions).forEach { session -> builtInSessions.remove(session)?.release() }
        if (config != null) {
            for (session in sessions) {
                val engine = engines.getOrPut(session) { SessionEngine(session, factory) { onLost(session) } }
                try {
                    engine.apply(config, active)
                    failures.remove(session)
                } catch (@Suppress("TooGenericExceptionCaught") e: RuntimeException) {
                    failures[session] = (failures[session] ?: 0) + 1
                    lastError = "${e.javaClass.simpleName}: ${e.message}"
                }
                applyBuiltIns(session, config, active)
            }
        }
        mutableState.value = BackendState(
            sessions = sessions.associateWith { session ->
                if (engines[session]?.isAttached == true) SessionStatus.ATTACHED else SessionStatus.FAILED
            }.filterKeys { config != null },
            lastError = lastError,
            refusedBuiltIns = builtInSessions.values.flatMap { it.failed }.toSet()
        )
        scheduleRetry()
    }

    private fun applyBuiltIns(session: Int, config: EngineConfig, active: Boolean) {
        val factory = builtIns ?: return
        val existing = builtInSessions[session]
        if (existing == null && (config.builtIn.isEmpty || !active)) return
        val target = existing ?: factory.create(session).also { builtInSessions[session] = it }
        target.apply(config.builtIn, active)
    }

    private fun onLost(session: Int) {
        scope.launch {
            engines[session]?.release()
            failures[session] = (failures[session] ?: 0) + 1
            lastError = "control of the effect on session $session was lost"
            wakeUp.trySend(Unit)
        }
    }

    private fun scheduleRetry() {
        retry?.cancel()
        val attempts = failures.values.maxOrNull() ?: return
        val wait = (FIRST_RETRY_MS shl (attempts - 1).coerceIn(0, MAX_RETRY_DOUBLINGS)).coerceAtMost(LONGEST_RETRY_MS)
        retry = scope.launch {
            delay(wait)
            wakeUp.trySend(Unit)
        }
    }

    private companion object {
        const val FIRST_RETRY_MS = 500L
        const val LONGEST_RETRY_MS = 30_000L
        const val MAX_RETRY_DOUBLINGS = 10
    }
}
