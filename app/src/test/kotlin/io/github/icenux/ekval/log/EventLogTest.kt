package io.github.icenux.ekval.log

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EventLogTest {
    private fun log() = EventLog(File(Files.createTempDirectory("log").toFile(), "events.log")) { 0L }

    @Test
    fun aLineCannotBreakIntoSeveral() {
        val log = log()
        log.add("one\ntwo\r\u0000three")
        assertEquals(1, log.lines.value.size)
        assertFalse(log.lines.value.single().contains('\n'))
    }

    @Test
    fun longEventsAndManyLinesAreCapped() {
        val log = log()
        log.add("x".repeat(10_000))
        assertTrue(log.lines.value.single().length < EventLog.MAX_EVENT_LENGTH + 40)
        repeat(EventLog.MAX_LINES + 50) { log.add("event $it") }
        assertEquals(EventLog.MAX_LINES, log.lines.value.size)
        assertTrue(log.lines.value.last().endsWith("event ${EventLog.MAX_LINES + 49}"))
    }
}
