package io.github.icenux.ekval.data.store

import io.github.icenux.ekval.data.sync.SyncFile
import kotlinx.serialization.SerializationException
import org.junit.Assert.assertTrue
import org.junit.Test

class TaggedJsonTest {
    private fun hostile(kind: String) = listOf(
        "",
        "[]",
        "\"text\"",
        "null",
        """{"kind":{}}""",
        """{"kind":[]}""",
        """{"kind":null}""",
        """{"kind":"$kind","schemaVersion":{}}""",
        """{"kind":"$kind","schemaVersion":[1]}""",
        """{"kind":"$kind","schemaVersion":"x"}""",
        """{"kind":"$kind","schemaVersion":1e300}""",
        """{"kind":"$kind","schemaVersion":null}""",
        """{"kind":"$kind","preset":[]}""",
        """{"kind":"$kind","preset":{"id":{},"name":"a","profile":{}}}""",
        """{"kind":"$kind","profiles":{"SPEAKER":{"postEq":{"left":[{"frequencyHz":{},"gainDb":1}]}}}}""",
        """{"kind":"$kind","profiles":{"NOT_AN_OUTPUT":{}}}""",
        """{"kind":"$kind","presets":{"a":1}}""",
        """{"kind":"$kind","changes":{"a":"soon"}}""",
        // Too large for a double: it would read as infinity.
        """{"kind":"$kind","profiles":{"SPEAKER":{"balance":1e400}}}""",
        """{"kind":"$kind","preset":{"id":"a","name":"a","profile":{"balance":1e400}}}""",
        """{"kind":"$kind","presets":[{"id":"a","name":"a","profile":{"balance":1e400}}]}"""
    )

    @Test
    fun everyMalformedShapeIsASerializationError() {
        val decoders = mapOf<String, (String) -> Any>(
            PresetFile.KIND to PresetJson::decode,
            BackupFile.KIND to BackupJson::decode,
            SyncFile.KIND to SyncFile::decode
        )
        for ((kind, decode) in decoders) {
            for (text in hostile(kind)) {
                // A kind ignores the keys of the others, so some shapes read as an empty file.
                val error = runCatching { decode(text) }.exceptionOrNull()
                assertTrue("$kind: '$text' threw $error", error == null || error is SerializationException)
            }
            for (text in hostile(kind).take(SHAPES_NO_KIND_ACCEPTS)) {
                val error = runCatching { decode(text) }.exceptionOrNull()
                assertTrue("$kind: '$text' gave $error", error is SerializationException)
            }
        }
    }

    private companion object {
        /** The first shapes of [hostile]: no file of any kind has them. */
        const val SHAPES_NO_KIND_ACCEPTS = 12
    }
}
