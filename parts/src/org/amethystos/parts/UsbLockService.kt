/*
 * SPDX-FileCopyrightText: 2026 AmethystOS
 * SPDX-License-Identifier: Apache-2.0
 */

package org.amethystos.parts

import android.app.KeyguardManager
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper

/**
 * Opt-in security guard: switches USB to charging-only (FUNCTION_NONE) when
 * the device locks so untrusted USB ports cannot access MTP/storage while
 * locked. Leaves ADB debugging untouched if explicitly enabled by the user.
 */
class UsbLockService : Service() {

    private val handler = Handler(Looper.getMainLooper())

    private val lockReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (!isEnabled(context)) return
            when (intent.action) {
                Intent.ACTION_SCREEN_ON -> handler.removeCallbacksAndMessages(null)
                Intent.ACTION_SCREEN_OFF -> {
                    handler.removeCallbacksAndMessages(null)
                    if (!restrictIfLocked(context)) {
                        // Keyguard often engages slightly after ACTION_SCREEN_OFF
                        handler.postDelayed({ restrictIfLocked(context) }, 1500L)
                    }
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
        }
        registerReceiver(lockReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        unregisterReceiver(lockReceiver)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun restrictIfLocked(context: Context): Boolean {
        val km = context.getSystemService(KeyguardManager::class.java)
        val locked = km?.isKeyguardLocked == true || km?.isDeviceLocked == true
        if (!locked) return false
        runCatching {
            val usb = context.getSystemService(UsbManager::class.java) ?: return true
            usb.setCurrentFunctions(UsbManager.FUNCTION_NONE)
        }
        return true
    }

    companion object {
        private const val PREFS_NAME = "amethyst_usb_lock"
        private const val KEY_ENABLED = "enabled"

        fun isEnabled(context: Context): Boolean =
            context.createDeviceProtectedStorageContext()
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getBoolean(KEY_ENABLED, false)

        fun setEnabled(context: Context, enabled: Boolean) {
            context.createDeviceProtectedStorageContext()
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_ENABLED, enabled)
                .apply()
        }
    }
}
