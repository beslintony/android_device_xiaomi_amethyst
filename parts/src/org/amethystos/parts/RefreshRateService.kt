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
    private var hadPerAppRefresh: Boolean = false
    private val mainHandler = Handler(Looper.getMainLooper())

    private val taskListener = object : TaskStackListener() {
        override fun onTaskStackChanged() {
            val rrEnabled = PerAppRefreshStore.isEnabled(this@RefreshRateService)
            val gameEnabled = GameModeHelper.isEnabled(this@RefreshRateService)
            if (!rrEnabled && !gameEnabled) {
                if (hadPerAppRefresh) {
                    hadPerAppRefresh = false
                    mainHandler.post { applyGlobalProfileRefreshRate() }
                }
                return
            }
            val topPkg = runCatching {
                ActivityTaskManager.getService()
                    .focusedRootTaskInfo
                    ?.topActivity
                    ?.packageName
            }.getOrNull() ?: return

            if (topPkg == lastPackage && rrEnabled == hadPerAppRefresh) return
            lastPackage = topPkg
            val restoreRefresh = hadPerAppRefresh && !rrEnabled
            hadPerAppRefresh = rrEnabled
            mainHandler.post {
                if (rrEnabled) {
                    applyForPackage(topPkg)
                } else if (restoreRefresh) {
                    applyGlobalProfileRefreshRate()
                }
                if (rrEnabled || gameEnabled) {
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

    private fun applyRefreshBounds(minHz: Float, peakHz: Float) {
        val cr = contentResolver
        val curPeak = Settings.System.getFloat(cr, "peak_refresh_rate", -1.0f)
        val curMin = Settings.System.getFloat(cr, "min_refresh_rate", -1.0f)
        if (curMin == minHz && curPeak == peakHz) return
        Settings.System.putFloat(cr, "peak_refresh_rate", peakHz)
        Settings.System.putFloat(cr, "min_refresh_rate", minHz)
    }

    private fun applyForPackage(packageName: String) {
        val mode = PerAppRefreshStore.getModeForPackage(this, packageName)
        when (mode) {
            PerAppRefreshStore.MODE_60HZ -> applyRefreshBounds(0.0f, 60.0f)
            PerAppRefreshStore.MODE_120HZ -> applyRefreshBounds(120.0f, 120.0f)
            else -> applyGlobalProfileRefreshRate()
        }
    }

    private fun applyGlobalProfileRefreshRate() {
        when (PerformanceProfileManager.getCurrentProfile()) {
            PerformanceProfileManager.PROFILE_BATTERY -> applyRefreshBounds(0.0f, 60.0f)
            PerformanceProfileManager.PROFILE_PERFORMANCE -> applyRefreshBounds(120.0f, 120.0f)
            else -> applyRefreshBounds(0.0f, 120.0f)
        }
    }
}
