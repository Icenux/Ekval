package io.github.icenux.ekval.log

import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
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

    fun add(event: String) {
        val line = "${format.format(Date(now()))}  $event"
        synchronized(lock) {
            val updated = (mutableLines.value + line).takeLast(MAX_LINES)
            mutableLines.value = updated
            runCatching { file.writeText(updated.joinToString("\n", postfix = "\n")) }
        }
    }

    fun clear() {
        synchronized(lock) {
            mutableLines.value = emptyList()
            runCatching { file.delete() }
        }
    }

    /** The whole log as one text, for export. */
    fun text(): String = lines.value.joinToString("\n", postfix = "\n")

    private fun read(): List<String> =
        runCatching { file.readLines().filter { it.isNotBlank() }.takeLast(MAX_LINES) }.getOrDefault(emptyList())

    private val format = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ROOT)

    companion object {
        const val MAX_LINES = 500
    }
}
