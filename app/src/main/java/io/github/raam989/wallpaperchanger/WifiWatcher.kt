package io.github.raam989.wallpaperchanger

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Handler
import android.os.Looper

/** The Wi-Fi connection as far as Android lets the app see it. */
sealed interface Wifi {
    data object Disconnected : Wifi

    /** Connected, but the name is withheld (missing permission or location is off). */
    data object Hidden : Wifi
    data class Connected(val name: String) : Wifi
}

/** Turns the quoted name Android reports into a plain one, or null if it is unknown. */
fun cleanSsid(raw: String?): String? {
    if (raw.isNullOrEmpty() || raw == "<unknown ssid>") return null
    val quoted = raw.length >= 2 && raw.startsWith('"') && raw.endsWith('"')
    return (if (quoted) raw.substring(1, raw.length - 1) else raw).ifEmpty { null }
}

/** Reports Wi-Fi changes on the main thread. */
class WifiWatcher(private val context: Context, private val onChange: (Wifi) -> Unit) {
    // Lazy, because a service has no usable context while it is being constructed.
    private val connectivity by lazy { context.getSystemService(ConnectivityManager::class.java) }
    private val handler = Handler(Looper.getMainLooper())
    private var callback: ConnectivityManager.NetworkCallback? = null
    private val networks = mutableMapOf<Network, String?>()
    private var reported: Wifi? = null

    fun start() {
        val request = NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI).build()
        val created = if (Build.VERSION.SDK_INT >= 31) {
            object : ConnectivityManager.NetworkCallback(FLAG_INCLUDE_LOCATION_INFO) {
                override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) =
                    seen(network, (capabilities.transportInfo as? WifiInfo)?.ssid)

                override fun onLost(network: Network) = lost(network)
            }
        } else {
            object : ConnectivityManager.NetworkCallback() {
                override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) =
                    seen(network, null)

                override fun onLost(network: Network) = lost(network)
            }
        }
        callback = created
        connectivity.registerNetworkCallback(request, created, handler)
    }

    fun stop() {
        callback?.let { connectivity.unregisterNetworkCallback(it) }
        callback = null
        networks.clear()
        reported = null
    }

    /** Reads the connection again, for example after a permission was granted. */
    fun refresh() {
        reported = null
        report()
    }

    private fun report() {
        val now = current()
        if (now == reported) return
        reported = now
        onChange(now)
    }

    private fun seen(network: Network, ssid: String?) {
        networks[network] = cleanSsid(ssid)
        report()
    }

    private fun lost(network: Network) {
        networks.remove(network)
        report()
    }

    private fun current(): Wifi {
        if (networks.isEmpty()) return Wifi.Disconnected
        val name = networks.values.firstNotNullOfOrNull { it } ?: readSsid(context)
        return if (name == null) Wifi.Hidden else Wifi.Connected(name)
    }

    companion object {
        /** The current Wi-Fi name, or null when offline or not allowed to know. */
        @Suppress("DEPRECATION")
        fun readSsid(context: Context): String? =
            cleanSsid(context.applicationContext.getSystemService(WifiManager::class.java)?.connectionInfo?.ssid)
    }
}
