package io.github.icenux.ekval.log

import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.Executors
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * What the service and the effect did, newest last, for the Log page and bug reports. Kept in a
 * file of the app so it survives a restart; only the newest [MAX_LINES] lines stay. Entries name
 * output types, never device names or addresses, and nothing leaves the phone unless the user
 * exports the file.
 */
class EventLog(private val file: File, private val now: () -> Long = System::currentTimeMillis) {
    private val lock = Any()
    private val mutableLines = MutableStateFlow(read())
    val lines: StateFlow<List<String>> = mutableLines.asStateFlow()

    /** Adds one line; control characters become spaces and a long event is cut short. Any thread may call it. */
    fun add(event: String) {
        val clean = event.map { if (it.isISOControl()) ' ' else it }.joinToString("").take(MAX_EVENT_LENGTH)
        synchronized(lock) {
            // Timed inside the lock, so the times run in the order of the lines.
            val line = "${format.format(Instant.ofEpochMilli(now()))}  $clean"
            val updated = (mutableLines.value + line).takeLast(MAX_LINES)
            mutableLines.value = updated
            val text = updated.joinToString("\n", postfix = "\n")
            // Receivers call this on the main thread; the disk is written elsewhere, newest last.
            writer.execute { runCatching { file.writeText(text) } }
        }
    }

    fun clear() {
        synchronized(lock) {
            mutableLines.value = emptyList()
            writer.execute { runCatching { file.delete() } }
        }
    }

    /** The whole log as one text, for export. */
    fun text(): String = lines.value.joinToString("\n", postfix = "\n")

    private fun read(): List<String> =
        runCatching { file.readLines().filter { it.isNotBlank() }.takeLast(MAX_LINES) }.getOrDefault(emptyList())

    private val writer = Executors.newSingleThreadExecutor { Thread(it, "ekval-log") }

    // Immutable, unlike SimpleDateFormat, so threads that log at once cannot garble a time.
    private val format = DateTimeFormatter.ofPattern(
        "yyyy-MM-dd HH:mm:ss",
        Locale.ROOT
    ).withZone(ZoneId.systemDefault())

    companion object {
        const val MAX_LINES = 500
        const val MAX_EVENT_LENGTH = 300
    }
}
