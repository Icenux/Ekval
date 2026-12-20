package io.github.icenux.ekval.audio.session

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** A playback session a player announced, with the package that announced it ("" when unknown). */
data class AnnouncedSession(val session: Int, val packageName: String)

/** Where the announced sessions outlive the process. */
interface SessionStore {
    fun load(): List<AnnouncedSession>

    fun save(sessions: List<AnnouncedSession>)
}

/**
 * The playback sessions other apps have announced. A player says "I opened session N" when it
 * starts and "I closed session N" when it is done; the effect is attached in between.
 *
 * The sessions are kept in [store], so a player that keeps playing gets the effect back after
 * this process restarts. A player that dies without saying "closed" cannot be noticed: nothing
 * a normal app can see tells that its session ended. So at most [capacity] sessions are kept and
 * the oldest announcement goes first; the sessions of an app that is stopped, updated or removed
 * go with it ([packageGone]).
 */
class SessionRegistry(private val store: SessionStore? = null, private val capacity: Int = MAX_SESSIONS) {
    private val owners = LinkedHashMap<Int, String>()
    private val mutableSessions = MutableStateFlow<Set<Int>>(emptySet())

    /** The announced sessions, without the global mix. */
    val sessions: StateFlow<Set<Int>> = mutableSessions.asStateFlow()

    init {
        store?.load()?.filter { it.session > 0 }?.forEach { owners[it.session] = it.packageName }
        trim()
        mutableSessions.value = owners.keys.toSet()
    }

    @Synchronized
    fun opened(session: Int, packageName: String?) {
        if (session <= 0) return
        // A session announced again is the newest one.
        owners.remove(session)
        // Any app can send the broadcast: only a well-formed package name is kept.
        owners[session] = packageName?.takeIf { PACKAGE.matches(it) }.orEmpty()
        trim()
        changed()
    }

    @Synchronized
    fun closed(session: Int) {
        if (owners.remove(session) != null) changed()
    }

    /** Forgets every session of [packageName], for when the app is stopped or removed. */
    @Synchronized
    fun packageGone(packageName: String) {
        if (packageName.isNotEmpty() && owners.values.removeAll { it == packageName }) changed()
    }

    /** Drops the oldest sessions beyond [capacity]. */
    private fun trim() {
        owners.keys.take((owners.size - capacity).coerceAtLeast(0)).forEach(owners::remove)
    }

    private fun changed() {
        mutableSessions.value = owners.keys.toSet()
        store?.save(owners.map { (session, owner) -> AnnouncedSession(session, owner) })
    }

    companion object {
        /** More players than this rarely play at once; each kept session holds effects in the audio server. */
        const val MAX_SESSIONS = 16

        /** What a package name looks like. */
        val PACKAGE = Regex("[A-Za-z][A-Za-z0-9_]{0,63}(\\.[A-Za-z][A-Za-z0-9_]{0,63}){0,7}")
    }
}
