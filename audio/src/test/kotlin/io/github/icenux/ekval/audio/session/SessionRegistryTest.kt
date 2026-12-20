package io.github.icenux.ekval.audio.session

import java.io.File
import java.nio.file.Files
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionRegistryTest {
    private val folder: File = Files.createTempDirectory("sessions").toFile()
    private val file = File(folder, "sessions")

    @After
    fun cleanUp() {
        folder.deleteRecursively()
    }

    private fun store(marker: String? = "boot 1") = FileSessionStore(file, marker) { it.run() }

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
    fun allSessionsOfAGoneAppAreForgotten() {
        val registry = SessionRegistry()
        registry.opened(11, "player.one")
        registry.opened(12, "player.one")
        registry.opened(13, null)
        registry.opened(14, "not a package\nname")
        registry.packageGone("player.one")
        assertEquals(setOf(13, 14), registry.sessions.value)
        // Sessions of unknown apps are not dropped by an empty name.
        registry.packageGone("")
        assertEquals(setOf(13, 14), registry.sessions.value)
    }

    @Test
    fun onlyTheNewestSessionsAreKept() {
        val registry = SessionRegistry(capacity = 3)
        (1..5).forEach { registry.opened(it, "player.one") }
        assertEquals(setOf(3, 4, 5), registry.sessions.value)
        // Announcing a session again makes it the newest.
        registry.opened(3, "player.one")
        registry.opened(6, "player.one")
        assertEquals(setOf(5, 3, 6), registry.sessions.value)
    }

    @Test
    fun sessionsOutliveTheProcess() {
        val first = SessionRegistry(store())
        first.opened(11, "player.one")
        first.opened(12, "player.two")
        first.closed(11)
        first.opened(13, "bad\tname")
        val second = SessionRegistry(store())
        assertEquals(setOf(12, 13), second.sessions.value)
        second.packageGone("player.two")
        assertEquals(setOf(13), SessionRegistry(store()).sessions.value)
    }

    @Test
    fun sessionsOfAnEarlierBootAreNotRestored() {
        SessionRegistry(store("boot 1")).opened(11, "player.one")
        assertTrue(SessionRegistry(store("boot 2")).sessions.value.isEmpty())
    }

    @Test
    fun withoutABootMarkerNothingIsKept() {
        SessionRegistry(store("boot 1")).opened(11, "player.one")
        SessionRegistry(store(null)).opened(12, "player.one")
        assertFalse(file.exists())
        assertTrue(SessionRegistry(store("boot 1")).sessions.value.isEmpty())
    }

    @Test
    fun aRestoredListLongerThanTheCapacityKeepsTheNewest() {
        val big = SessionRegistry(store(), capacity = 10)
        (1..10).forEach { big.opened(it, "player.one") }
        assertEquals((8..10).toSet(), SessionRegistry(store(), capacity = 3).sessions.value)
    }

    @Test
    fun aDamagedFileIsReadAsFarAsItMakesSense() {
        file.writeText("boot 1\n11\tplayer.one\nnonsense\n-4\tplayer.two\n12\n")
        assertEquals(setOf(11, 12), SessionRegistry(store()).sessions.value)
    }
}
