package io.github.icenux.ekval.audio.session

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The playback sessions other apps have announced. A player says "I opened session N" when it
 * starts and "I closed session N" when it is done; the effect is attached in between.
 */
class SessionRegistry {
    private val owners = LinkedHashMap<Int, String>()
    private val mutableSessions = MutableStateFlow<Set<Int>>(emptySet())

    /** The announced sessions, without the global mix. */
    val sessions: StateFlow<Set<Int>> = mutableSessions.asStateFlow()

    @Synchronized
    fun opened(session: Int, packageName: String?) {
        if (session <= 0) return
        owners[session] = packageName.orEmpty()
        publish()
    }

    @Synchronized
    fun closed(session: Int) {
        if (owners.remove(session) != null) publish()
    }

    /** Forgets every session of [packageName], for when the app is stopped or removed. */
    @Synchronized
    fun packageGone(packageName: String) {
        if (owners.values.removeAll { it == packageName }) publish()
    }

    @Synchronized
    fun clear() {
        owners.clear()
        publish()
    }

    @Synchronized
    fun owners(): Map<Int, String> = LinkedHashMap(owners)

    private fun publish() {
        mutableSessions.value = owners.keys.toSet()
    }
}
