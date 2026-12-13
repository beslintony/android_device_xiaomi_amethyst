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
 * locked, and restores the user's previous USB functions when unlocked.
 */
class UsbLockService : Service() {

    private val handler = Handler(Looper.getMainLooper())
    private var savedFunctions: Long? = null

    private val lockReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (!isEnabled(context)) return
            when (intent.action) {
                Intent.ACTION_SCREEN_ON -> handler.removeCallbacksAndMessages(null)
                Intent.ACTION_USER_PRESENT -> {
                    handler.removeCallbacksAndMessages(null)
                    restoreOnUnlock(context)
                }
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
            addAction(Intent.ACTION_USER_PRESENT)
        }
        registerReceiver(lockReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        restoreOnUnlock(this)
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
            val current = usb.currentFunctions
            if (savedFunctions == null && current != UsbManager.FUNCTION_NONE) {
                savedFunctions = current
            }
            usb.setCurrentFunctions(UsbManager.FUNCTION_NONE)
        }
        return true
    }

    private fun restoreOnUnlock(context: Context) {
        val prev = savedFunctions ?: return
        savedFunctions = null
        runCatching {
            val usb = context.getSystemService(UsbManager::class.java) ?: return
            usb.setCurrentFunctions(prev)
        }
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
