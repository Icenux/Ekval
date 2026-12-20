package io.github.icenux.ekval.audio.session

import java.io.File
import java.io.IOException
import java.util.concurrent.Executor

/**
 * Keeps the announced sessions in [file], one per line after a first line with [bootMarker].
 * Session ids are only valid until the device restarts, so a file written before another boot is
 * ignored; without a marker nothing is kept. The file belongs in a folder that is never backed
 * up: its ids mean nothing on another device. Writing happens on [writer], newest last.
 */
class FileSessionStore(private val file: File, private val bootMarker: String?, private val writer: Executor) :
    SessionStore {
    override fun load(): List<AnnouncedSession> {
        if (bootMarker == null) return emptyList()
        val lines = try {
            file.readLines()
        } catch (@Suppress("SwallowedException") e: IOException) {
            return emptyList()
        }
        if (lines.firstOrNull() != bootMarker) return emptyList()
        return lines.drop(1).mapNotNull(::parse)
    }

    override fun save(sessions: List<AnnouncedSession>) {
        val text = bootMarker?.let { marker ->
            buildString {
                appendLine(marker)
                sessions.forEach { appendLine("${it.session}$SEPARATOR${it.packageName}") }
            }
        }
        writer.execute { write(text) }
    }

    private fun write(text: String?) {
        try {
            if (text == null) {
                file.delete()
                return
            }
            file.parentFile?.mkdirs()
            // A new file replaces the old one at once, so a crash never leaves half a list.
            val next = File(file.path + ".new")
            next.writeText(text)
            if (!next.renameTo(file)) next.delete()
        } catch (@Suppress("SwallowedException") e: IOException) {
            // Without the file the sessions are only lost after a restart, as before.
        }
    }

    private fun parse(line: String): AnnouncedSession? {
        val session = line.substringBefore(SEPARATOR).toIntOrNull()?.takeIf { it > 0 } ?: return null
        val owner = line.substringAfter(SEPARATOR, "")
        return AnnouncedSession(session, owner.takeIf { SessionRegistry.PACKAGE.matches(it) }.orEmpty())
    }

    private companion object {
        const val SEPARATOR = '\t'
    }
}
