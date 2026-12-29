package com.focuslock.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.focuslock.domain.model.BlockLog
import com.focuslock.domain.model.BlockType
import com.focuslock.data.repository.BlockLogRepository
import com.focuslock.presentation.ui.lockscreen.LockOverlayActivity
import com.focuslock.service.security.TrustedTimeManager
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import timber.log.Timber
import javax.inject.Inject

@AndroidEntryPoint
class TimeChangeReceiver : BroadcastReceiver() {

    @Inject lateinit var trustedTimeManager: TrustedTimeManager
    @Inject lateinit var blockLogRepository: BlockLogRepository

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action == Intent.ACTION_TIME_CHANGED || action == Intent.ACTION_TIMEZONE_CHANGED) {
            Timber.w("Time/timezone change detected: $action")
            val pending = goAsync()
            CoroutineScope(Dispatchers.Default).launch {
                try {
                    withTimeoutOrNull(8_000L) {
                        // Compare against previous monotonic anchor BEFORE re-anchoring so manipulation is recorded.
                        val tampered = runCatching { trustedTimeManager.checkForTamper() }.getOrDefault(false)
                        if (tampered) {
                            Timber.w("Clock manipulation confirmed against monotonic anchor")
                        }
                        blockLogRepository.logBlock(
                            BlockLog(
                                ruleId = null,
                                type = BlockType.TIME_CHANGE_DETECTED,
                                targetPackage = null,
                                targetDomain = null
                            )
                        )
                        val lockIntent = Intent(context, LockOverlayActivity::class.java).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            putExtra(
                                LockOverlayActivity.EXTRA_REASON,
                                "Time/timezone change detected. Focus Lock is protecting your rules."
                            )
                        }
                        runCatching { context.startActivity(lockIntent) }
                            .onFailure { Timber.w(it, "Could not launch LockOverlayActivity from background") }
                    }
                } catch (t: Throwable) {
                    Timber.e(t, "Failed handling time change")
                } finally {
                    runCatching { pending.finish() }
                }
            }
        }
    }
}
