package io.github.icenux.ekval.sync

import android.content.Context
import io.github.icenux.ekval.data.store.SettingsStore
import io.github.icenux.ekval.log.EventLog
import java.io.IOException
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** What the backup page shows about the sync. */
data class SyncState(
    val server: String? = null,
    val user: String? = null,
    /** The folder on the server; null while there is no account. */
    val folder: String? = null,
    val status: SyncStatus? = null,
    val running: Boolean = false,
    /** An account is saved but its password can no longer be read; it must be entered again. */
    val needsPassword: Boolean = false
)

/** The WebDAV sync of the app: its account, its state and when it runs. */
class SyncController(
    private val context: Context,
    private val settings: SettingsStore,
    private val log: EventLog,
    private val clock: () -> Long = System::currentTimeMillis
) {
    private val accounts = SyncAccountStore(context)
    private val mutableState = MutableStateFlow(SyncState())
    private val lock = Mutex()
    val state: StateFlow<SyncState> = mutableState.asStateFlow()

    /** Shows the saved account, syncs once now and again after every change of a profile or preset. */
    fun start(scope: CoroutineScope) {
        scope.launch(Dispatchers.IO) {
            refresh()
            if (accounts.load() != null) {
                SyncWorker.schedulePeriodic(context)
                SyncWorker.schedule(context, 0)
            }
        }
        scope.launch {
            settings.settings.map { it.changes to it.removed }.distinctUntilChanged().drop(1).collect {
                if (mutableState.value.server != null) SyncWorker.schedule(context, CHANGE_DELAY_S)
            }
        }
    }

    /** Checks the account against the server without saving it; null when it works. */
    suspend fun test(account: SyncAccount): SyncError? = withContext(Dispatchers.IO) {
        syncErrorOf {
            WebDav(account).run {
                ensureFolder()
                read()
            }
            null
        }
    }

    /** Saves [account] and syncs; false when the password could not be stored, and nothing changed. */
    suspend fun save(account: SyncAccount): Boolean = withContext(Dispatchers.IO) {
        val saved = accounts.save(account)
        if (saved) {
            SyncWorker.schedulePeriodic(context)
            SyncWorker.schedule(context, 0)
        } else {
            log.add("sync: the password could not be stored")
        }
        refresh()
        saved
    }

    /** Stops syncing and forgets the account; the file on the server stays. */
    suspend fun remove() = withContext(Dispatchers.IO) {
        SyncWorker.cancel(context)
        accounts.clear()
        refresh()
    }

    fun syncSoon() = SyncWorker.schedule(context, 0)

    /** One sync now; null when it went through or there is no account. */
    suspend fun runNow(): SyncError? = lock.withLock {
        val account = withContext(Dispatchers.IO) { accounts.load() } ?: return null
        mutableState.value = mutableState.value.copy(running = true)
        // Whatever happens, even cancellation, the page stops showing a sync that runs.
        try {
            val error = withContext(Dispatchers.IO) {
                syncErrorOf {
                    val server = WebDav(account)
                    runCatching { server.ensureFolder() }
                    Synchronizer(settings, server).run()
                }
            }
            withContext(Dispatchers.IO) { accounts.saveStatus(SyncStatus(clock(), error)) }
            // The kind of failure only: the log never holds the address or the account.
            log.add(if (error == null) "sync: done" else "sync: failed, ${error.name.lowercase()}")
            return error
        } finally {
            refresh()
        }
    }

    private fun refresh() {
        val account = accounts.load()
        val locked = if (account == null) accounts.locked() else null
        mutableState.value = if (locked != null) {
            SyncState(locked.server, locked.user, locked.folder, accounts.status(), needsPassword = true)
        } else {
            SyncState(account?.server, account?.user, account?.folder, accounts.status())
        }
    }

    private companion object {
        const val CHANGE_DELAY_S = 30L
    }
}

/**
 * Runs [block] and turns every failure into what the page shows: the error a [WebDavException]
 * names, a network error for other I/O failures and a server error for anything unexpected.
 * Cancellation is passed on.
 */
@Suppress("TooGenericExceptionCaught") // Nothing a server or an address does may crash the app.
inline fun syncErrorOf(block: () -> SyncError?): SyncError? = try {
    block()
} catch (e: CancellationException) {
    throw e
} catch (e: WebDavException) {
    e.error
} catch (ignored: IOException) {
    SyncError.NETWORK
} catch (ignored: RuntimeException) {
    SyncError.SERVER
}
