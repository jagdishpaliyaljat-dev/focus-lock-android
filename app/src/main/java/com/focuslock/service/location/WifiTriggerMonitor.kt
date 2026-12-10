package com.focuslock.service.location

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiManager
import android.os.Build
import com.focuslock.data.repository.RuleRepository
import com.focuslock.service.blocking.BlockingStateStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class WifiTriggerMonitor @Inject constructor(
    @ApplicationContext private val context: Context,
    private val ruleRepository: RuleRepository,
    private val blockingStateStore: BlockingStateStore
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var registered = false

    fun start() {
        if (registered) return
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val request = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .build()
        runCatching {
            cm.registerNetworkCallback(request, callback)
            registered = true
            Timber.i("WifiTriggerMonitor started")
        }.onFailure { Timber.e(it, "Failed to register wifi callback") }
    }

    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            evaluateWifi()
        }

        override fun onLost(network: Network) {
            scope.launch { clearWifiRules() }
        }

        override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
            evaluateWifi()
        }
    }

    fun evaluateWifi() {
        scope.launch {
            val ssid = getCurrentSsid() ?: return@launch
            val rules = runCatching { ruleRepository.getEnabledRulesSync() }.getOrDefault(emptyList())
            rules.forEach { rule ->
                val ruleSsid = rule.wifiSsid?.trim()?.removeSurrounding("\"")
                if (!ruleSsid.isNullOrBlank() && ruleSsid.equals(ssid, ignoreCase = true)) {
                    blockingStateStore.setLocationActive(rule.id, true)
                    Timber.i("Rule activated by WiFi SSID match: ${rule.name}")
                }
            }
        }
    }

    private suspend fun clearWifiRules() {
        val rules = runCatching { ruleRepository.getEnabledRulesSync() }.getOrDefault(emptyList())
        rules.forEach { rule ->
            if (!rule.wifiSsid.isNullOrBlank()) {
                // Only clear WiFi-activated rules; geofence may re-activate if still inside.
                // Phase 3 simplification: clear and let geofence reassert on next event.
                blockingStateStore.setLocationActive(rule.id, false)
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun getCurrentSsid(): String? {
        return try {
            val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            val info = wifiManager.connectionInfo ?: return null
            val ssid = info.ssid?.removeSurrounding("\"")
            if (ssid.isNullOrBlank() || ssid == "<unknown ssid>") null else ssid
        } catch (t: Throwable) {
            Timber.w(t, "Failed to read SSID")
            null
        }
    }
}
