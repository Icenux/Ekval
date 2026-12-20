package io.github.icenux.ekval.sync

import io.github.icenux.ekval.data.model.OutputType
import io.github.icenux.ekval.data.model.Preset
import io.github.icenux.ekval.data.model.Profile
import io.github.icenux.ekval.data.store.SettingsStore
import io.github.icenux.ekval.data.sync.DELETION_KEPT_MS
import io.github.icenux.ekval.data.sync.SyncFile
import io.github.icenux.ekval.data.sync.SyncKey
import java.nio.file.Files
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class SynchronizerTest {
    private val server = MockWebServer()

    @Before
    fun start() = server.start()

    @After
    fun stop() = server.close()

    private fun webDav(password: String = "secret") = WebDav(
        SyncAccount(server.url("/dav/").toString(), "Ekval", "user", password),
        allowHttp = true
    )

    private fun store(scope: kotlinx.coroutines.CoroutineScope, now: Long) =
        SettingsStore.create(Files.createTempDirectory("sync").resolve("settings.json").toFile(), scope) { now }

    private fun served(file: SyncFile, etag: String) =
        MockResponse(code = 200, body = SyncFile.encode(file), headers = okhttp3.Headers.headersOf("ETag", "\"$etag\""))

    @Test
    fun theFirstSyncUploadsTheLocalProfiles() = runTest {
        val store = store(backgroundScope, 100)
        store.update { it.copy(profiles = mapOf(OutputType.SPEAKER to Profile(balance = 0.4))) }
        server.enqueue(MockResponse(code = 404))
        server.enqueue(MockResponse(code = 201))

        assertNull(Synchronizer(store, webDav()).run())

        assertEquals("GET", server.takeRequest().method)
        val put = server.takeRequest()
        assertEquals("PUT", put.method)
        assertEquals("/dav/Ekval/ekval-sync.json", put.url.encodedPath)
        assertEquals("*", put.headers["If-None-Match"])
        val uploaded = SyncFile.decode(put.body!!.utf8())
        assertEquals(0.4, uploaded.profiles.getValue(OutputType.SPEAKER).balance, 0.0)
        assertEquals(100L, uploaded.changes[SyncKey.profile(OutputType.SPEAKER)])
    }

    @Test
    fun aNewerProfileOnTheServerArrivesAndNothingIsWrittenBack() = runTest {
        val store = store(backgroundScope, 100)
        store.update { it.copy(profiles = mapOf(OutputType.SPEAKER to Profile(balance = 0.4))) }
        val remote = SyncFile(
            profiles = mapOf(OutputType.SPEAKER to Profile(balance = -0.4)),
            changes = mapOf(SyncKey.profile(OutputType.SPEAKER) to 500L)
        )
        server.enqueue(
            MockResponse(
                code = 200,
                body = SyncFile.encode(remote),
                headers = okhttp3.Headers.headersOf("ETag", "\"v1\"")
            )
        )

        assertNull(Synchronizer(store, webDav()).run())

        assertEquals(-0.4, store.settings.first().profileFor(OutputType.SPEAKER).balance, 0.0)
        assertEquals(1, server.requestCount)
    }

    @Test
    fun aWriteInBetweenStartsTheRoundAgain() = runTest {
        val store = store(backgroundScope, 100)
        store.update { it.copy(profiles = mapOf(OutputType.SPEAKER to Profile(balance = 0.4))) }
        val other = SyncFile(
            profiles = mapOf(OutputType.BLUETOOTH to Profile(balance = 0.2)),
            changes = mapOf(SyncKey.profile(OutputType.BLUETOOTH) to 50L)
        )
        server.enqueue(MockResponse(code = 404))
        server.enqueue(MockResponse(code = 412))
        server.enqueue(
            MockResponse(
                code = 200,
                body = SyncFile.encode(other),
                headers = okhttp3.Headers.headersOf("ETag", "\"v2\"")
            )
        )
        server.enqueue(MockResponse(code = 204))

        assertNull(Synchronizer(store, webDav()).run())

        repeat(3) { server.takeRequest() }
        val put = server.takeRequest()
        assertEquals("\"v2\"", put.headers["If-Match"])
        val uploaded = SyncFile.decode(put.body!!.utf8())
        assertEquals(setOf(OutputType.SPEAKER, OutputType.BLUETOOTH), uploaded.profiles.keys)
    }

    @Test
    fun expiredDeletionRecordsAreUploadedOnceWithoutThemAndThenTheSyncConverges() = runTest {
        val now = 10 * DELETION_KEPT_MS
        val store = store(backgroundScope, now)
        store.replace { settings, _ -> settings.copy(removed = mapOf(SyncKey.preset("old") to 1L)) }
        val expired = SyncFile(removed = mapOf(SyncKey.preset("gone") to 2L, SyncKey.profile(OutputType.USB) to 3L))
        server.enqueue(served(expired, "v1"))
        server.enqueue(MockResponse(code = 204))

        assertNull(Synchronizer(store, webDav()).run())

        assertEquals("GET", server.takeRequest().method)
        val put = server.takeRequest()
        assertEquals("PUT", put.method)
        val uploaded = SyncFile.decode(put.body!!.utf8())
        assertTrue(uploaded.removed.isEmpty())
        assertTrue(store.settings.first().removed.isEmpty())

        server.enqueue(served(uploaded, "v2"))

        assertNull(Synchronizer(store, webDav()).run())

        assertEquals("GET", server.takeRequest().method)
        assertEquals(3, server.requestCount)
    }

    @Test
    fun aWrongPasswordIsReported() = runTest {
        server.enqueue(MockResponse(code = 401))
        assertEquals(SyncError.AUTH, Synchronizer(store(backgroundScope, 1), webDav("wrong")).run())
    }

    @Test
    fun plainHttpIsRefused() = runTest {
        val account = SyncAccount("http://example.invalid/dav", "", "user", "secret")
        assertEquals(
            SyncError.NOT_HTTPS,
            runCatching {
                WebDav(account)
            }.exceptionOrNull()?.let { (it as WebDavException).error }
        )
    }

    @Test
    fun presetsInAnotherOrderThanOnTheServerAreNotWrittenAgain() = runTest {
        val store = store(backgroundScope, 100)
        val first = Preset("1", "One", Profile())
        val second = Preset("2", "Two", Profile(balance = 0.1))
        store.update { it.copy(presets = listOf(second, first)) }
        val remote = SyncFile.of(store.settings.first()).let { it.copy(presets = it.presets.reversed()) }
        server.enqueue(
            MockResponse(
                code = 200,
                body = SyncFile.encode(remote),
                headers = okhttp3.Headers.headersOf("ETag", "\"v1\"")
            )
        )

        assertNull(Synchronizer(store, webDav()).run())

        assertEquals(1, server.requestCount)
    }
}
