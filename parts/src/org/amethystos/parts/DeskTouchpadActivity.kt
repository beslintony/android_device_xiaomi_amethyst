/*
 * SPDX-FileCopyrightText: 2026 AmethystOS
 * SPDX-License-Identifier: Apache-2.0
 */

package org.amethystos.parts

import android.app.Activity
import android.graphics.Color
import android.media.AudioManager
import android.os.Bundle
import android.view.Gravity
import android.view.KeyEvent
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Low-power immersive OLED Desk surface + media remote for Wireless Desk (Miracast / WFD).
 * Keeps the screen awake at minimal brightness with system bars hidden to avoid
 * OLED burn-in, lets the user tap to toggle brightness, control TV media/volume,
 * and exit with one tap.
 */
class DeskTouchpadActivity : Activity() {

    private var dimmed = true

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        applyBrightness(0.03f)

        val audioManager = getSystemService(AudioManager::class.java)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.BLACK)
            gravity = Gravity.CENTER
            setPadding(48, 48, 48, 48)
            setOnClickListener {
                dimmed = !dimmed
                applyBrightness(if (dimmed) 0.03f else 0.15f)
            }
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
            setPadding(0, 24, 0, 36)
        }

        val mediaRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 36)
        }

        fun makeRemoteButton(label: String, onClick: () -> Unit): Button =
            Button(this).apply {
                text = label
                setTextColor(0xFFC9A7FF.toInt())
                setBackgroundColor(0xFF221C2E.toInt())
                setPadding(36, 20, 36, 20)
                setOnClickListener { onClick() }
            }

        mediaRow.addView(makeRemoteButton("Vol −") {
            audioManager?.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, 0)
        })
        mediaRow.addView(makeRemoteButton("Play / Pause") {
            audioManager?.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE))
            audioManager?.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE))
        })
        mediaRow.addView(makeRemoteButton("Vol +") {
            audioManager?.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, 0)
        })

        val exitButton = Button(this).apply {
            text = getString(R.string.desk_touchpad_exit)
            setTextColor(0xFF141218.toInt())
            setBackgroundColor(0xFFC9A7FF.toInt())
            setPadding(48, 24, 48, 24)
            setOnClickListener { finish() }
        }

        root.addView(title)
        root.addView(hint)
        root.addView(mediaRow)
        root.addView(exitButton)
        setContentView(root)

        window.insetsController?.apply {
            hide(WindowInsets.Type.systemBars())
            systemBarsBehavior =
                WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    private fun applyBrightness(level: Float) {
        window.attributes = window.attributes.apply {
            screenBrightness = level
        }
    }
}
