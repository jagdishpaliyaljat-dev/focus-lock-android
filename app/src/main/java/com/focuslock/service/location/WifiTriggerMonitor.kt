package com.focuslock.service.location

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.Build
import com.focuslock.data.repository.RuleRepository
import com.focuslock.domain.model.RuleTriggerType
import com.focuslock.service.blocking.BlockingStateStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineExceptionHandler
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
    private val exceptionHandler = CoroutineExceptionHandler { _, throwable ->
        Timber.e(throwable, "Uncaught coroutine error in WifiTriggerMonitor")
    }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default + exceptionHandler)
    @Volatile private var registered = false
    @Volatile private var lastEvaluatedSsid: String? = null
    @Volatile private var hasEvaluatedOnce = false

    @Synchronized
    fun start() {
        if (registered) return
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        if (cm == null) {
            Timber.w("ConnectivityManager unavailable; skipping WifiTriggerMonitor registration")
            return
        }
        val request = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .build()
        val cb = buildCallback()
        runCatching {
            cm.registerNetworkCallback(request, cb)
            registered = true
            Timber.i("WifiTriggerMonitor started")
        }.onFailure { Timber.e(it, "Failed to register wifi callback") }
    }

    private fun buildCallback(): ConnectivityManager.NetworkCallback {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            object : ConnectivityManager.NetworkCallback(FLAG_INCLUDE_LOCATION_INFO) {
                override fun onAvailable(network: Network) {
                    evaluateWifi(force = true)
                }

                override fun onLost(network: Network) {
                    // Re-evaluate against whatever Wi-Fi is still connected instead of blindly wiping all.
                    evaluateWifi(force = true)
                }

                override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                    val info = networkCapabilities.transportInfo as? WifiInfo
                    evaluateWifi(explicitSsid = extractCleanSsid(info), force = false)
                }
            }
        } else {
            object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    evaluateWifi(force = true)
                }

                override fun onLost(network: Network) {
                    evaluateWifi(force = true)
                }

                override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                    evaluateWifi(force = false)
                }
            }
        }
    }

    fun evaluateWifi(explicitSsid: String? = null, force: Boolean = true) {
        scope.launch {
            val ssid = explicitSsid ?: getCurrentSsid()
            // Skip repeated Room queries when onCapabilitiesChanged fires only for RSSI signal updates.
            if (!force && hasEvaluatedOnce && ssid == lastEvaluatedSsid) return@launch
            hasEvaluatedOnce = true
            lastEvaluatedSsid = ssid

            val rules = runCatching { ruleRepository.getEnabledRulesSync() }
                .getOrDefault(emptyList())
                .filter { it.triggerType == RuleTriggerType.LOCATION_OR_WIFI }

            val matchingIds = mutableSetOf<String>()
            if (!ssid.isNullOrBlank()) {
                rules.forEach { rule ->
                    val ruleSsid = rule.wifiSsid?.trim()?.removeSurrounding("\"")
                    if (!ruleSsid.isNullOrBlank() && ruleSsid.equals(ssid, ignoreCase = true)) {
                        matchingIds.add(rule.id)
                        Timber.i("Rule activated by WiFi SSID match: ${rule.name}")
                    }
                }
            }
            // Update Wi-Fi triggers atomically in one refresh; active geofence triggers stay untouched.
            blockingStateStore.setActiveWifiRuleIds(matchingIds)
        }
    }

    private fun extractCleanSsid(info: WifiInfo?): String? {
        val raw = info?.ssid?.removeSurrounding("\"") ?: return null
        return if (raw.isBlank() || raw == "<unknown ssid>") null else raw
    }

    @Suppress("DEPRECATION")
    private fun getCurrentSsid(): String? {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                val caps = cm?.getNetworkCapabilities(cm.activeNetwork)
                val modern = extractCleanSsid(caps?.transportInfo as? WifiInfo)
                if (modern != null) return modern
            }
            val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
                ?: return null
            extractCleanSsid(wifiManager.connectionInfo)
        } catch (t: Throwable) {
            Timber.w(t, "Failed to read SSID")
            null
        }
    }
}
