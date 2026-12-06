package io.github.icenux.ekval.audio.session

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionRegistryTest {
    @Test
    fun sessionsAppearWhenOpenedAndDisappearWhenClosed() {
        val registry = SessionRegistry()
        registry.opened(11, "player.one")
        registry.opened(12, "player.two")
        assertEquals(setOf(11, 12), registry.sessions.value)
        registry.closed(11)
        assertEquals(setOf(12), registry.sessions.value)
        registry.closed(99)
        assertEquals(setOf(12), registry.sessions.value)
    }

    @Test
    fun theGlobalMixAndInvalidIdsAreNotSessions() {
        val registry = SessionRegistry()
        registry.opened(0, "player.one")
        registry.opened(-1, "player.one")
        assertTrue(registry.sessions.value.isEmpty())
    }

    @Test
    fun openingTwiceIsHarmless() {
        val registry = SessionRegistry()
        registry.opened(11, "player.one")
        registry.opened(11, "player.one")
        registry.closed(11)
        assertTrue(registry.sessions.value.isEmpty())
    }

    @Test
    fun allSessionsOfARemovedAppAreForgotten() {
        val registry = SessionRegistry()
        registry.opened(11, "player.one")
        registry.opened(12, "player.one")
        registry.opened(13, null)
        registry.packageGone("player.one")
        assertEquals(setOf(13), registry.sessions.value)
        assertEquals(mapOf(13 to ""), registry.owners())
        registry.clear()
        assertTrue(registry.sessions.value.isEmpty())
    }
}
