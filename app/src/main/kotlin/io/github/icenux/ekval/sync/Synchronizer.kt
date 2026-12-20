package io.github.icenux.ekval.sync

import io.github.icenux.ekval.data.store.NewerSchemaException
import io.github.icenux.ekval.data.store.SettingsStore
import io.github.icenux.ekval.data.sync.SyncFile
import io.github.icenux.ekval.data.sync.mergedWith
import java.io.IOException
import kotlinx.serialization.SerializationException

/**
 * One synchronization: read the server's file, merge it item by item into the settings, and write
 * the result back unless the server already has it. When another phone writes in between, the
 * round starts again with its file. Deletion records past their time are dropped from the merged
 * result, so the server loses them with the next write ([io.github.icenux.ekval.data.sync.prunedAt]).
 */
class Synchronizer(private val store: SettingsStore, private val server: WebDav) {
    /** Null when the sync went through, otherwise what stopped it. */
    suspend fun run(): SyncError? = try {
        if (round()) null else SyncError.SERVER
    } catch (e: WebDavException) {
        e.error
    } catch (ignored: NewerSchemaException) {
        SyncError.NEWER
    } catch (ignored: SerializationException) {
        SyncError.INVALID
    } catch (ignored: IOException) {
        SyncError.NETWORK
    }

    private suspend fun round(): Boolean {
        repeat(ATTEMPTS) {
            val remote = server.read()
            val remoteFile = remote?.let { SyncFile.decode(it.text) } ?: SyncFile()
            val merged = SyncFile.of(store.replace { settings, now -> settings.mergedWith(remoteFile, now) })
            if (remote != null && merged.sameItemsAs(remoteFile)) return true
            if (server.write(SyncFile.encode(merged), remote)) return true
        }
        return false
    }

    private companion object {
        const val ATTEMPTS = 3
    }
}
