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
import android.os.IBinder

/**
 * Opt-in security guard: switches USB to charging-only (FUNCTION_NONE) when
 * the device locks so untrusted USB ports cannot access MTP/storage while
 * locked. Leaves ADB debugging untouched if explicitly enabled by the user.
 */
class UsbLockService : Service() {

    private val lockReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (!isEnabled(context)) return
            val km = context.getSystemService(KeyguardManager::class.java)
            if (intent.action == Intent.ACTION_SCREEN_OFF && km?.isKeyguardLocked == true) {
                restrictUsbData(context)
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        registerReceiver(lockReceiver, IntentFilter(Intent.ACTION_SCREEN_OFF))
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onDestroy() {
        unregisterReceiver(lockReceiver)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun restrictUsbData(context: Context) {
        runCatching {
            val usb = context.getSystemService(UsbManager::class.java) ?: return
            usb.setCurrentFunctions(UsbManager.FUNCTION_NONE)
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
