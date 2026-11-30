package com.example.fsreview

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("agent", MODE_PRIVATE)
        val title = TextView(this).apply {
            text = "FamilySearch Review Agent\n\nProcesses up to 20 review items. Uncertain handwriting stops the batch."
            textSize = 18f
            gravity = Gravity.CENTER
            setPadding(24, 32, 24, 24)
        }
        val enable = Button(this).apply {
            text = "Enable Accessibility"
            setOnClickListener { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        }
        val start = Button(this).apply {
            text = "Start agent"
            setOnClickListener { prefs.edit().putBoolean("running", true).putInt("processed", 0).apply(); text = "Agent armed — return to Get Involved" }
        }
        val stop = Button(this).apply {
            text = "Stop agent"
            setOnClickListener { prefs.edit().putBoolean("running", false).apply(); text = "Agent stopped" }
        }
        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; setPadding(24,24,24,24)
            addView(title); addView(enable); addView(start); addView(stop)
        })
    }
}
