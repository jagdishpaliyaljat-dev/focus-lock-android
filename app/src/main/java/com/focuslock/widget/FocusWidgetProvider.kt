package com.focuslock.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.focuslock.R
import com.focuslock.presentation.ui.MainActivity
import com.focuslock.service.BlockingForegroundService
import com.focuslock.service.blocking.BlockingStateStore
import com.focuslock.service.security.SecurityStateStore
import com.focuslock.service.study.PomodoroEngine
import com.focuslock.service.study.PomodoroPhase
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.Calendar

/**
 * Clean Alabaster home screen widget showing live protection/Pomodoro status,
 * today's study minutes, and a 1-tap "Study 50m" launcher button.
 */
class FocusWidgetProvider : AppWidgetProvider() {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface WidgetEntryPoint {
        fun securityStateStore(): SecurityStateStore
        fun blockingStateStore(): BlockingStateStore
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        if (appWidgetIds.isEmpty()) return
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                kotlinx.coroutines.withTimeoutOrNull(8_000L) {
                    updateWidgets(context, appWidgetManager, appWidgetIds)
                }
            } finally {
                runCatching { pendingResult.finish() }
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            ACTION_START_STUDY_50M -> {
                val pendingResult = goAsync()
                CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                    try {
                        kotlinx.coroutines.withTimeoutOrNull(8_000L) {
                            val ep = EntryPointAccessors.fromApplication(
                                context.applicationContext,
                                WidgetEntryPoint::class.java
                            )
                            val store = ep.securityStateStore()
                            val prefs = store.focusModePrefsFlow.first()
                            val next = PomodoroEngine.startStudy(
                                subject = prefs.pomodoroState.subject.ifBlank { "Deep Study" },
                                studyMinutes = 50,
                                breakMinutes = 10
                            )
                            store.updatePomodoroState(next)
                            BlockingForegroundService.syncRules(context)
                            refreshAll(context)
                        }
                    } finally {
                        runCatching { pendingResult.finish() }
                    }
                }
            }
            ACTION_REFRESH -> {
                val mgr = AppWidgetManager.getInstance(context)
                val ids = mgr.getAppWidgetIds(ComponentName(context, FocusWidgetProvider::class.java))
                if (ids.isNotEmpty()) {
                    onUpdate(context, mgr, ids)
                }
            }
        }
    }

    private suspend fun updateWidgets(
        context: Context,
        manager: AppWidgetManager,
        ids: IntArray
    ) {
        val ep = EntryPointAccessors.fromApplication(context.applicationContext, WidgetEntryPoint::class.java)
        val prefs = ep.securityStateStore().focusModePrefsFlow.first()
        val sessions = ep.securityStateStore().studySessionsFlow.first()
        val activeCount = ep.blockingStateStore().activeRuleCount.value
        val now = System.currentTimeMillis()
        val cal = Calendar.getInstance().apply {
            timeInMillis = now
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val todayStudyMinutes = sessions
            .filter { it.endedAtEpochMs >= cal.timeInMillis }
            .sumOf { it.minutes }

        val statusLabel = when {
            prefs.pomodoroState.phase == PomodoroPhase.STUDY && now < prefs.pomodoroState.phaseEndsAtEpochMs -> {
                val remMin = ((prefs.pomodoroState.phaseEndsAtEpochMs - now + 59_999L) / 60_000L).toInt()
                "STUDY • ${prefs.pomodoroState.subject} (${remMin}m left)"
            }
            prefs.pomodoroState.phase == PomodoroPhase.BREAK && now < prefs.pomodoroState.phaseEndsAtEpochMs -> {
                val remMin = ((prefs.pomodoroState.phaseEndsAtEpochMs - now + 59_999L) / 60_000L).toInt()
                "BREAK • No Reels (${remMin}m left)"
            }
            prefs.isExamLockActive(now) -> "EXAM LOCK ACTIVE"
            activeCount > 0 -> "PROTECTED • $activeCount rule(s)"
            else -> "READY TO FOCUS"
        }

        val studyText = "Today: ${todayStudyMinutes / 60}h ${todayStudyMinutes % 60}m"

        val openIntent = PendingIntent.getActivity(
            context,
            10,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val startIntent = PendingIntent.getBroadcast(
            context,
            11,
            Intent(context, FocusWidgetProvider::class.java).apply { action = ACTION_START_STUDY_50M },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        ids.forEach { widgetId ->
            val views = RemoteViews(context.packageName, R.layout.widget_focus_lock).apply {
                setTextViewText(R.id.widget_status, statusLabel)
                setTextViewText(R.id.widget_study_today, studyText)
                setOnClickPendingIntent(R.id.widget_root, openIntent)
                setOnClickPendingIntent(R.id.widget_start_study_btn, startIntent)
            }
            manager.updateAppWidget(widgetId, views)
        }
    }

    companion object {
        const val ACTION_START_STUDY_50M = "com.focuslock.widget.START_STUDY_50M"
        const val ACTION_REFRESH = "com.focuslock.widget.REFRESH"

        fun refreshAll(context: Context) {
            runCatching {
                val mgr = AppWidgetManager.getInstance(context)
                val ids = mgr.getAppWidgetIds(ComponentName(context, FocusWidgetProvider::class.java))
                if (ids.isEmpty()) return
                val intent = Intent(context, FocusWidgetProvider::class.java).apply {
                    action = ACTION_REFRESH
                }
                context.sendBroadcast(intent)
            }
        }
    }
}
