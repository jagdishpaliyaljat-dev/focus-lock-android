package com.focuslock.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.focuslock.data.repository.RuleRepository
import com.focuslock.service.BlockingForegroundService
import com.focuslock.service.location.GeofenceManager
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject

@AndroidEntryPoint
class BootReceiver : BroadcastReceiver() {

    @Inject lateinit var ruleRepository: RuleRepository
    @Inject lateinit var geofenceManager: GeofenceManager

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action == Intent.ACTION_BOOT_COMPLETED ||
            action == "android.intent.action.QUICKBOOT_POWERON" ||
            action == "com.htc.intent.action.QUICKBOOT_POWERON"
        ) {
            Timber.i("Boot completed - restoring Focus Lock services")
            BlockingForegroundService.start(context)
            // Restore VPN filtering if consent already granted
            val vpnPrepare = android.net.VpnService.prepare(context)
            if (vpnPrepare == null) {
                context.startService(android.content.Intent(context, com.focuslock.service.FilteringVpnService::class.java))
            } else {
                Timber.w("VPN consent required after boot; user must re-enable VPN filtering")
            }
            val pendingResult = goAsync()
            CoroutineScope(Dispatchers.Default).launch {
                try {
                    val rules = ruleRepository.getEnabledRulesSync()
                    geofenceManager.registerRules(rules)
                    Timber.i("Restored ${rules.size} geofences on boot")
                } catch (t: Throwable) {
                    Timber.e(t, "Failed to restore rules on boot")
                } finally {
                    pendingResult.finish()
                }
            }
        }
    }
}
