package io.github.icenux.ekval.data.store

import android.content.Context
import androidx.datastore.core.CorruptionException
import androidx.datastore.core.DataStore
import androidx.datastore.core.DataStoreFactory
import androidx.datastore.core.Serializer
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import io.github.icenux.ekval.data.model.Settings
import io.github.icenux.ekval.data.sync.stampedSince
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.SerializationException

internal object SettingsSerializer : Serializer<Settings> {
    override val defaultValue: Settings = Settings()

    override suspend fun readFrom(input: InputStream): Settings = try {
        SettingsJson.decode(input.readBytes().decodeToString())
    } catch (e: SerializationException) {
        throw CorruptionException("cannot read settings", e)
    }

    override suspend fun writeTo(t: Settings, output: OutputStream) {
        output.write(SettingsJson.encode(t).encodeToByteArray())
    }
}

/**
 * Persistent settings. An unreadable file is replaced by defaults instead of crashing the app.
 * Every update stamps the profiles and presets it changes with the time from [clock].
 */
class SettingsStore internal constructor(
    private val store: DataStore<Settings>,
    private val clock: () -> Long = System::currentTimeMillis
) {
    val settings: Flow<Settings> get() = store.data

    suspend fun update(transform: (Settings) -> Settings): Settings =
        store.updateData { before -> transform(before).stampedSince(before, clock()) }

    /** Replaces the settings as they are, with the times they carry; for merging a sync. */
    suspend fun replace(transform: (Settings) -> Settings): Settings = store.updateData { transform(it) }

    companion object {
        const val FILE_NAME = "settings.json"

        fun create(context: Context, scope: CoroutineScope): SettingsStore =
            create(File(context.filesDir, "datastore/$FILE_NAME"), scope)

        fun create(file: File, scope: CoroutineScope, clock: () -> Long = System::currentTimeMillis): SettingsStore =
            SettingsStore(
                DataStoreFactory.create(
                    serializer = SettingsSerializer,
                    corruptionHandler = ReplaceFileCorruptionHandler { Settings() },
                    scope = scope,
                    produceFile = { file }
                ),
                clock
            )
    }
}
