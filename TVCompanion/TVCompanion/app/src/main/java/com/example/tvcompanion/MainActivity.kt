package com.example.tvcompanion

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

/** Shows the pairing code and the steps to turn on pointer control. */
class MainActivity : Activity() {
    private lateinit var codeView: TextView
    private lateinit var statusView: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(48, 48, 48, 48)
        }

        column.addView(TextView(this).apply {
            text = "TV Companion"
            textSize = 28f
            gravity = Gravity.CENTER
        })
        column.addView(TextView(this).apply {
            text = "Enter this code in the TV Remote app on your phone:"
            textSize = 18f
            gravity = Gravity.CENTER
            setPadding(0, 24, 0, 8)
        })
        codeView = TextView(this).apply {
            textSize = 44f
            gravity = Gravity.CENTER
        }
        column.addView(codeView)
        column.addView(Button(this).apply {
            text = "New code"
            setOnClickListener {
                CompanionService.regenerateCode()
                showCode()
            }
        })

        statusView = TextView(this).apply {
            textSize = 16f
            gravity = Gravity.CENTER
            setPadding(0, 32, 0, 16)
        }
        column.addView(statusView)
        column.addView(Button(this).apply {
            text = "Turn on pointer control"
            setOnClickListener {
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }
        })

        setContentView(column, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        startService(Intent(this, CompanionService::class.java))
    }

    override fun onResume() {
        super.onResume()
        showCode()
        statusView.text = if (PointerService.instance != null) {
            "Pointer control is on."
        } else {
            "Pointer control is off. Turn it on in Accessibility settings to move and click with the phone."
        }
    }

    private fun showCode() {
        codeView.text = CompanionService.code
    }
}
