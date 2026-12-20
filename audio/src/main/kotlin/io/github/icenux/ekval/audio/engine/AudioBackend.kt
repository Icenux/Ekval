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
    /** The kind of the last error reported by the platform, for the diagnostics page. */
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
}

/**
 * [AudioBackend] that owns one effect per session. All platform calls run one after another on
 * [scope]'s dispatcher. Creation is retried with a growing delay, because the platform refuses
 * the effect for a moment after the app is installed and whenever the audio server restarts.
 * Built-in effects the platform refuses are retried the same way, but only [MAX_BUILT_IN_ATTEMPTS]
 * times: a device may list an effect it cannot run. Kinds outside [supportedBuiltIns] are never
 * created.
 */
class EffectBackend(
    private val factory: EngineEffectFactory,
    private val scope: CoroutineScope,
    private val builtIns: BuiltInFactory? = null,
    supportedBuiltIns: () -> Set<BuiltInKind> = { BuiltInKind.entries.toSet() }
) : AudioBackend {
    private val supported by lazy(LazyThreadSafetyMode.NONE, supportedBuiltIns)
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
    private val builtInFailures = HashMap<Int, Int>()
    private var builtInRetryDue = false
    private var lastError: String? = null
    private var retry: Job? = null

    init {
        scope.launch {
            for (ignored in wakeUp) {
                try {
                    reconcile()
                } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
                    // Whatever went wrong, the next change or retry must still be handled.
                    lastError = e.javaClass.simpleName
                    mutableState.value = mutableState.value.copy(lastError = lastError)
                    scheduleRetry()
                }
            }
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

    private fun reconcile() {
        val config: EngineConfig?
        val active: Boolean
        val sessions: Set<Int>
        synchronized(lock) {
            config = wantedConfig
            active = wantedActive
            sessions = wantedSessions
        }
        val retryBuiltIns = builtInRetryDue
        builtInRetryDue = false
        (engines.keys - sessions).forEach { session ->
            engines.remove(session)?.release()
            failures.remove(session)
        }
        (builtInSessions.keys - sessions).forEach { session ->
            builtInSessions.remove(session)?.release()
            builtInFailures.remove(session)
        }
        if (config != null) {
            for (session in sessions) {
                val engine = engines.getOrPut(session) { SessionEngine(session, factory) { onLost(session) } }
                try {
                    engine.apply(config, active)
                    failures.remove(session)
                } catch (@Suppress("TooGenericExceptionCaught") e: RuntimeException) {
                    failures[session] = (failures[session] ?: 0) + 1
                    // The kind only: a message can carry anything.
                    lastError = e.javaClass.simpleName
                }
                applyBuiltIns(session, config, active, retryBuiltIns)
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

    private fun applyBuiltIns(session: Int, config: EngineConfig, active: Boolean, retryDue: Boolean) {
        val factory = builtIns ?: return
        val wanted = config.builtIn.restrictedTo(supported)
        val existing = builtInSessions[session]
        if (existing == null && (wanted.isEmpty || !active)) return
        val target = existing ?: factory.create(session).also { builtInSessions[session] = it }
        val attempts = builtInFailures[session] ?: 0
        val refusedNow = target.apply(wanted, active, retryRefused = retryDue && attempts < MAX_BUILT_IN_ATTEMPTS)
        when {
            target.failed.isEmpty() -> builtInFailures.remove(session)
            refusedNow.isNotEmpty() -> builtInFailures[session] = attempts + 1
        }
    }

    private fun onLost(session: Int) {
        scope.launch {
            engines[session]?.release()
            failures[session] = (failures[session] ?: 0) + 1
            lastError = "control lost"
            wakeUp.trySend(Unit)
        }
    }

    private fun scheduleRetry() {
        retry?.cancel()
        val builtInAttempts = builtInFailures.values.filter { it < MAX_BUILT_IN_ATTEMPTS }.maxOrNull()
        val attempts = listOfNotNull(failures.values.maxOrNull(), builtInAttempts).maxOrNull() ?: return
        val wait = (FIRST_RETRY_MS shl (attempts - 1).coerceIn(0, MAX_RETRY_DOUBLINGS)).coerceAtMost(LONGEST_RETRY_MS)
        retry = scope.launch {
            delay(wait)
            if (builtInAttempts != null) builtInRetryDue = true
            wakeUp.trySend(Unit)
        }
    }

    companion object {
        /** How often a refused built-in effect is tried before it is left off until its setting changes. */
        const val MAX_BUILT_IN_ATTEMPTS = 8

        private const val FIRST_RETRY_MS = 500L
        private const val LONGEST_RETRY_MS = 30_000L
        private const val MAX_RETRY_DOUBLINGS = 10
    }
}
