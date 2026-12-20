package io.github.icenux.ekval.log

import java.io.File
import java.nio.file.Files
import java.util.concurrent.CountDownLatch
import java.util.concurrent.atomic.AtomicLong
import kotlin.concurrent.thread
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

    @Test
    fun threadsThatLogAtOnceKeepEveryLineWhole() {
        // Different times per call, so a shared formatter would mix up digits between threads.
        val clock = AtomicLong()
        val log = EventLog(File(Files.createTempDirectory("log").toFile(), "events.log")) {
            clock.addAndGet(86_399_999L)
        }
        val threads = 8
        val perThread = 60
        val start = CountDownLatch(1)
        val workers = List(threads) { worker ->
            thread {
                start.await()
                repeat(perThread) { log.add("worker $worker event $it") }
            }
        }
        start.countDown()
        workers.forEach { it.join() }
        val lines = log.lines.value
        assertEquals(threads * perThread, lines.size)
        val shape = Regex("""\d{4}-\d{2}-\d{2} \d{2}:\d{2}:\d{2} {2}worker \d event \d+""")
        lines.forEach { assertTrue(it, shape.matches(it)) }
        val times = lines.map { it.take(19) }
        assertEquals("every time is told apart", times.size, times.toSet().size)
    }
}
