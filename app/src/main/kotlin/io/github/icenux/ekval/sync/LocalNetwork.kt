package io.github.icenux.ekval.sync

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import java.net.Inet6Address
import java.net.InetAddress
import java.net.UnknownHostException
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * Android 17 asks the user before an app reaches the local network. A sync server at home needs
 * that permission; one on the internet does not, so it is asked only for a local address.
 */
object LocalNetwork {
    /** Only asked on Android 17 and newer, where it exists; older versions let every app in. */
    const val PERMISSION = "android.permission.ACCESS_LOCAL_NETWORK"

    /**
     * Whether the permission is needed for [server] and not granted yet. Resolves the name, so it
     * must not run on the main thread.
     */
    fun mustAsk(context: Context, server: String): Boolean = Build.VERSION.SDK_INT >= ANDROID_17 &&
        context.checkSelfPermission(PERMISSION) != PackageManager.PERMISSION_GRANTED &&
        isLocal(server)

    fun isLocal(server: String): Boolean {
        val host = server.trim().toHttpUrlOrNull()?.host ?: return false
        if (host.endsWith(".local", ignoreCase = true) || host.endsWith(".home.arpa", ignoreCase = true)) return true
        val addresses = try {
            InetAddress.getAllByName(host).toList()
        } catch (ignored: UnknownHostException) {
            return false
        }
        return addresses.any(::isLocal)
    }

    /** Private, link-local and loopback ranges, the shared range of carrier NAT, and unique local IPv6. */
    fun isLocal(address: InetAddress): Boolean {
        if (address.isSiteLocalAddress || address.isLinkLocalAddress || address.isLoopbackAddress) return true
        val bytes = address.address
        val first = bytes[0].toInt() and BYTE
        return if (address is Inet6Address) {
            first and UNIQUE_LOCAL_MASK == UNIQUE_LOCAL
        } else {
            first == CGNAT_FIRST && (bytes[1].toInt() and BYTE) and CGNAT_MASK == CGNAT_SECOND
        }
    }

    private const val ANDROID_17 = 37
    private const val BYTE = 0xFF
    private const val UNIQUE_LOCAL_MASK = 0xFE
    private const val UNIQUE_LOCAL = 0xFC
    private const val CGNAT_FIRST = 100
    private const val CGNAT_MASK = 0xC0
    private const val CGNAT_SECOND = 64
}
