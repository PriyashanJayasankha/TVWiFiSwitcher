package com.example.tvwifiswitcher.wifi

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class WifiDisplayState(
    val networkName: String,
    val isConnected: Boolean,
    val subtitle: String = "Connected"
)

class WifiStatusReader(context: Context) {

    private val appContext = context.applicationContext
    private val connectivityManager =
        appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    private val wifiManager =
        appContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
    private val locationManager =
        appContext.getSystemService(Context.LOCATION_SERVICE) as LocationManager

    private val _wifiState = MutableStateFlow(readCurrentWifi())
    val wifiState: StateFlow<WifiDisplayState> = _wifiState.asStateFlow()

    private var networkCallback: ConnectivityManager.NetworkCallback? = null

    fun hasLocationPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun isLocationEnabled(): Boolean {
        return LocationManagerCompat.isLocationEnabled(locationManager)
    }

    fun startObserving() {
        stopObserving()
        refresh()

        val callback = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            object : ConnectivityManager.NetworkCallback(FLAG_INCLUDE_LOCATION_INFO) {
                override fun onCapabilitiesChanged(
                    network: Network,
                    networkCapabilities: NetworkCapabilities
                ) {
                    val info = networkCapabilities.transportInfo as? WifiInfo
                    updateFromWifiInfo(info, networkCapabilities)
                }

                override fun onLost(network: Network) {
                    refresh()
                }
            }
        } else {
            object : ConnectivityManager.NetworkCallback() {
                override fun onCapabilitiesChanged(
                    network: Network,
                    networkCapabilities: NetworkCapabilities
                ) {
                    refresh()
                }

                override fun onLost(network: Network) {
                    refresh()
                }
            }
        }

        val request = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .addTransportType(NetworkCapabilities.TRANSPORT_ETHERNET)
            .build()

        try {
            connectivityManager.registerNetworkCallback(request, callback)
            networkCallback = callback
        } catch (_: Exception) {
            // Fall back to manual refresh
        }
    }

    fun stopObserving() {
        networkCallback?.let {
            try {
                connectivityManager.unregisterNetworkCallback(it)
            } catch (_: Exception) {
                // Ignore if already unregistered
            }
        }
        networkCallback = null
    }

    fun refresh() {
        _wifiState.value = readCurrentWifi()
    }

    private fun updateFromWifiInfo(
        wifiInfo: WifiInfo?,
        capabilities: NetworkCapabilities
    ) {
        if (capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) &&
            !capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
        ) {
            _wifiState.value = WifiDisplayState(
                networkName = "Ethernet",
                isConnected = true,
                subtitle = "Wired connection"
            )
            return
        }

        val ssid = cleanSsid(wifiInfo?.ssid) ?: cleanSsid(readLegacySsid())
        if (ssid != null) {
            _wifiState.value = WifiDisplayState(
                networkName = ssid,
                isConnected = true,
                subtitle = "Connected"
            )
        } else {
            _wifiState.value = buildUnknownWifiState()
        }
    }

    @Suppress("DEPRECATION")
    private fun readLegacySsid(): String? {
        return try {
            wifiManager.connectionInfo?.ssid
        } catch (_: SecurityException) {
            null
        }
    }

    private fun readCurrentWifi(): WifiDisplayState {
        val activeNetwork = connectivityManager.activeNetwork
        val capabilities = connectivityManager.getNetworkCapabilities(activeNetwork)

        if (capabilities == null) {
            return WifiDisplayState(
                networkName = "Not Connected",
                isConnected = false,
                subtitle = "No active network"
            )
        }

        if (capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) &&
            !capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
        ) {
            return WifiDisplayState(
                networkName = "Ethernet",
                isConnected = true,
                subtitle = "Wired connection"
            )
        }

        if (!capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
            return WifiDisplayState(
                networkName = "Not Connected",
                isConnected = false,
                subtitle = "No Wi-Fi connection"
            )
        }

        val transportSsid = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            cleanSsid((capabilities.transportInfo as? WifiInfo)?.ssid)
        } else {
            null
        }
        val ssid = transportSsid ?: cleanSsid(readLegacySsid())

        return if (ssid != null) {
            WifiDisplayState(
                networkName = ssid,
                isConnected = true,
                subtitle = "Connected"
            )
        } else {
            buildUnknownWifiState()
        }
    }

    private fun buildUnknownWifiState(): WifiDisplayState {
        val hint = when {
            !hasLocationPermission() -> "Allow Location permission for SSID"
            !isLocationEnabled() -> "Enable TV Location for SSID"
            else -> "Connected"
        }
        return WifiDisplayState(
            networkName = "Unknown Network",
            isConnected = true,
            subtitle = hint
        )
    }

    private fun cleanSsid(raw: String?): String? {
        val cleaned = raw?.trim()?.removePrefix("\"")?.removeSuffix("\"").orEmpty()
        if (cleaned.isBlank() || cleaned.equals("<unknown ssid>", ignoreCase = true)) {
            return null
        }
        return cleaned
    }
}
