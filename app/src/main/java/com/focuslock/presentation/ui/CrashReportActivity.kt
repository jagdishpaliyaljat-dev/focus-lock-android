package com.focuslock.presentation.ui

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.focuslock.util.CrashReporter

/**
 * Zero-dependency fallback screen running in an isolated ":crash" process.
 * Avoids Compose, Hilt, Room, DataStore, and custom fonts so crash details can
 * always be viewed and copied even when the main process crashes on launch.
 */
class CrashReportActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val report = intent?.getStringExtra(EXTRA_REPORT)?.takeIf { it.isNotBlank() }
            ?: CrashReporter.readLastCrash(this)
            ?: "No crash report details found."

        val density = resources.displayMetrics.density
        fun dp(value: Int): Int = (value * density).toInt()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#FAF9F6"))
            setPadding(dp(20), dp(48), dp(20), dp(24))
        }

        val title = TextView(this).apply {
            text = "Focus Lock Crash Report"
            setTextColor(Color.parseColor("#181816"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
            typeface = Typeface.DEFAULT_BOLD
        }
        root.addView(title)

        val subtitle = TextView(this).apply {
            text = "Tap Copy Error and share it so this crash can be fixed right away."
            setTextColor(Color.parseColor("#5F5E59"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setPadding(0, dp(6), 0, dp(14))
        }
        root.addView(subtitle)

        val buttons = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(14))
        }

        val copyBtn = Button(this).apply {
            text = "Copy Error"
            setOnClickListener {
                val ok = CrashReporter.copyToClipboard(this@CrashReportActivity, report)
                Toast.makeText(
                    this@CrashReportActivity,
                    if (ok) "Crash report copied!" else "Could not copy",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
        buttons.addView(copyBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

        val openBtn = Button(this).apply {
            text = "Open App"
            setOnClickListener {
                val launch = Intent(this@CrashReportActivity, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                    putExtra(EXTRA_SKIP_CRASH_PROMPT, true)
                }
                runCatching { startActivity(launch) }
                finish()
            }
        }
        buttons.addView(openBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

        val clearBtn = Button(this).apply {
            text = "Clear"
            setOnClickListener {
                CrashReporter.clearLastCrash(this@CrashReportActivity)
                Toast.makeText(this@CrashReportActivity, "Crash report cleared", Toast.LENGTH_SHORT).show()
                finish()
            }
        }
        buttons.addView(clearBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.8f))

        root.addView(buttons)

        val scroll = ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#FFFFFF"))
        }
        val body = TextView(this).apply {
            text = report
            setTextColor(Color.parseColor("#2A2A27"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            typeface = Typeface.MONOSPACE
            setTextIsSelectable(true)
            setPadding(dp(12), dp(12), dp(12), dp(12))
        }
        scroll.addView(body)
        root.addView(
            scroll,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        )

        setContentView(root)
    }

    companion object {
        const val EXTRA_REPORT = "extra_crash_report"
        const val EXTRA_SKIP_CRASH_PROMPT = "extra_skip_crash_prompt"
    }
}
