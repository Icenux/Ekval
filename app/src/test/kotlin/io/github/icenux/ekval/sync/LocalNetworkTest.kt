package io.github.icenux.ekval.sync

import java.net.InetAddress
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalNetworkTest {
    private fun local(ip: String) = LocalNetwork.isLocal(InetAddress.getByName(ip))

    @Test
    fun homeAddressesAreLocal() {
        for (ip in listOf(
            "192.168.1.10",
            "10.0.0.2",
            "172.16.5.1",
            "127.0.0.1",
            "169.254.1.1",
            "100.100.1.1",
            "fd12::1",
            "fe80::1"
        )) {
            assertTrue(ip, local(ip))
        }
        assertTrue(LocalNetwork.isLocal("https://nas.local/dav"))
        assertTrue(LocalNetwork.isLocal("https://192.168.0.5:8443/remote.php/dav"))
    }

    @Test
    fun internetAddressesAreNot() {
        for (ip in listOf("8.8.8.8", "100.128.0.1", "1.1.1.1", "2001:db8::1")) assertFalse(ip, local(ip))
        assertFalse(LocalNetwork.isLocal("not an address"))
    }
}
