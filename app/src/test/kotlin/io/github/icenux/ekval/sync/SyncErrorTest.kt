package io.github.icenux.ekval.sync

import java.io.IOException
import kotlinx.coroutines.CancellationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncErrorTest {
    @Test
    fun everyFailureBecomesAnErrorTheUserCanRead() {
        assertNull(syncErrorOf { null })
        assertEquals(SyncError.NEWER, syncErrorOf { SyncError.NEWER })
        assertEquals(SyncError.AUTH, syncErrorOf { throw WebDavException(SyncError.AUTH, "HTTP 401") })
        assertEquals(SyncError.NETWORK, syncErrorOf { throw IOException("reset") })
        assertEquals(SyncError.SERVER, syncErrorOf { throw IllegalStateException("unexpected") })
    }

    @Test
    fun anAddressThatDoesNotParseIsAnErrorNotACrash() {
        val account = SyncAccount("https://a b", "Ekval", "user@user.abc", "secret")
        assertEquals(SyncError.NOT_HTTPS, syncErrorOf { WebDav(account).read().let { null } })
    }

    @Test
    fun cancellationIsPassedOn() {
        assertThrows(CancellationException::class.java) { syncErrorOf { throw CancellationException("stop") } }
    }

    @Test
    fun onlyAddressesThatParseAsHttpsAreAccepted() {
        assertTrue(WebDav.isHttpsAddress("https://git.example.ts.net/dav"))
        assertTrue(WebDav.isHttpsAddress(" https://git.example.ts.net:8443/remote.php/dav/files/user/ "))
        for (address in listOf("", "https://", "https://a b", "http://git.example.ts.net", "git.example.ts.net")) {
            assertFalse(address, WebDav.isHttpsAddress(address))
        }
    }
}
