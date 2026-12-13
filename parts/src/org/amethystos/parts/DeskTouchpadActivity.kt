/*
 * SPDX-FileCopyrightText: 2026 AmethystOS
 * SPDX-License-Identifier: Apache-2.0
 */

package org.amethystos.parts

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Minimal low-power OLED touchpad surface for Wireless Desk (Miracast / WFD).
 * Keeps the screen awake at minimal brightness so the phone stays cool while
 * docked and casting to an external TV or monitor.
 */
class DeskTouchpadActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.attributes = window.attributes.apply {
            screenBrightness = 0.05f
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.BLACK)
            gravity = Gravity.CENTER
            setPadding(48, 48, 48, 48)
        }

        val title = TextView(this).apply {
            text = getString(R.string.desk_touchpad_title)
            setTextColor(0xFFC9A7FF.toInt())
            textSize = 20f
            gravity = Gravity.CENTER
        }

        val hint = TextView(this).apply {
            text = getString(R.string.desk_touchpad_hint)
            setTextColor(0xFF958AA5.toInt())
            textSize = 14f
            gravity = Gravity.CENTER
            setPadding(0, 24, 0, 0)
        }

        root.addView(title)
        root.addView(hint)
        setContentView(root)
    }
}
