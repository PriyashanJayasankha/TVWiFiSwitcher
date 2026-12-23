package com.example.tvwifiswitcher

import android.Manifest
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.example.tvwifiswitcher.ui.TvVpnScreen
import com.example.tvwifiswitcher.vpn.RouterVpnController
import com.example.tvwifiswitcher.wifi.WifiStatusReader

class MainActivity : ComponentActivity() {

    private var hasRequestedLocationPermission = false

    private lateinit var vpnController: RouterVpnController
    private lateinit var wifiStatusReader: WifiStatusReader

    private val locationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        wifiStatusReader.startObserving()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setBackgroundDrawableResource(android.R.color.transparent)

        hasRequestedLocationPermission =
            savedInstanceState?.getBoolean(KEY_REQUESTED_LOCATION, false) ?: false

        vpnController = RouterVpnController(this)
        wifiStatusReader = WifiStatusReader(this)

        setContent {
            val vpnState by vpnController.state.collectAsState()
            val wifiState by wifiStatusReader.wifiState.collectAsState()
            TvVpnScreen(
                wifiState = wifiState,
                vpnState = vpnState,
                hiddenWebView = vpnController.webView,
                onStartVpn = { vpnController.startVpn() },
                onStopVpn = { vpnController.stopVpn() },
                onOpenWifiSettings = { openWifiSettings() },
                onRefresh = {
                    wifiStatusReader.startObserving()
                    vpnController.reload()
                }
            )
        }
    }

    override fun onResume() {
        super.onResume()
        wifiStatusReader.startObserving()
        requestLocationPermissionIfNeeded()
        vpnController.onForeground()
    }

    override fun onPause() {
        super.onPause()
        wifiStatusReader.stopObserving()
        vpnController.onBackground()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(KEY_REQUESTED_LOCATION, hasRequestedLocationPermission)
    }

    override fun onDestroy() {
        wifiStatusReader.stopObserving()
        vpnController.destroy()
        super.onDestroy()
    }

    private fun requestLocationPermissionIfNeeded() {
        if (!hasRequestedLocationPermission && !wifiStatusReader.hasLocationPermission()) {
            hasRequestedLocationPermission = true
            locationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }

    private fun openWifiSettings() {
        startActivity(Intent(Settings.ACTION_WIFI_SETTINGS))
    }

    companion object {
        private const val KEY_REQUESTED_LOCATION = "has_requested_location"
    }
}
