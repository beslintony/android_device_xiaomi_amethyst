/*
 * SPDX-FileCopyrightText: 2026 AmethystOS
 * SPDX-License-Identifier: Apache-2.0
 */

package org.amethystos.parts

import android.app.ActivityTaskManager
import android.app.Service
import android.app.TaskStackListener
import android.content.Intent
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings

/**
 * Event-driven per-app refresh rate enforcer using TaskStackListener
 * (zero polling, zero idle wakeups).
 */
class RefreshRateService : Service() {

    private var lastPackage: String? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    private val taskListener = object : TaskStackListener() {
        override fun onTaskStackChanged() {
            val rrEnabled = PerAppRefreshStore.isEnabled(this@RefreshRateService)
            val gameEnabled = GameModeHelper.isEnabled(this@RefreshRateService)
            if (!rrEnabled && !gameEnabled) return
            val topPkg = runCatching {
                ActivityTaskManager.getService()
                    .focusedRootTaskInfo
                    ?.topActivity
                    ?.packageName
            }.getOrNull() ?: return

            if (topPkg == lastPackage) return
            lastPackage = topPkg
            mainHandler.post {
                if (rrEnabled) {
                    applyForPackage(topPkg)
                    ThermalProfileHelper.applyForPackage(this@RefreshRateService, topPkg)
                }
                GameModeHelper.onForegroundPackageChanged(this@RefreshRateService, topPkg)
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        runCatching {
            ActivityTaskManager.getService().registerTaskStackListener(taskListener)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onDestroy() {
        mainHandler.removeCallbacksAndMessages(null)
        runCatching {
            ActivityTaskManager.getService().unregisterTaskStackListener(taskListener)
        }
        applyGlobalProfileRefreshRate()
        ThermalProfileHelper.restoreGlobalDefault()
        GameModeHelper.restoreIfActive(this)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun applyForPackage(packageName: String) {
        val mode = PerAppRefreshStore.getModeForPackage(this, packageName)
        val cr = contentResolver
        when (mode) {
            PerAppRefreshStore.MODE_60HZ -> {
                Settings.System.putFloat(cr, "peak_refresh_rate", 60.0f)
                Settings.System.putFloat(cr, "min_refresh_rate", 60.0f)
            }
            PerAppRefreshStore.MODE_120HZ -> {
                Settings.System.putFloat(cr, "peak_refresh_rate", 120.0f)
                Settings.System.putFloat(cr, "min_refresh_rate", 120.0f)
            }
            else -> applyGlobalProfileRefreshRate()
        }
    }

    private fun applyGlobalProfileRefreshRate() {
        val cr = contentResolver
        when (PerformanceProfileManager.getCurrentProfile()) {
            PerformanceProfileManager.PROFILE_BATTERY -> {
                Settings.System.putFloat(cr, "peak_refresh_rate", 60.0f)
                Settings.System.putFloat(cr, "min_refresh_rate", 60.0f)
            }
            PerformanceProfileManager.PROFILE_PERFORMANCE -> {
                Settings.System.putFloat(cr, "peak_refresh_rate", 120.0f)
                Settings.System.putFloat(cr, "min_refresh_rate", 120.0f)
            }
            else -> {
                Settings.System.putFloat(cr, "peak_refresh_rate", 120.0f)
                Settings.System.putFloat(cr, "min_refresh_rate", 60.0f)
            }
        }
    }
}
