/*
 * SPDX-FileCopyrightText: 2026 AmethystOS
 * SPDX-License-Identifier: Apache-2.0
 */

package org.amethystos.parts

import android.app.ActivityTaskManager
import android.app.Service
import android.app.TaskStackListener
import android.content.Intent
import android.os.IBinder
import android.provider.Settings

/**
 * Event-driven per-app refresh rate enforcer using TaskStackListener
 * (zero polling, zero idle wakeups).
 */
class RefreshRateService : Service() {

    private var lastPackage: String? = null

    private val taskListener = object : TaskStackListener() {
        override fun onTaskStackChanged() {
            if (!PerAppRefreshStore.isEnabled(this@RefreshRateService)) return
            val topPkg = runCatching {
                ActivityTaskManager.getService()
                    .focusedRootTaskInfo
                    ?.topActivity
                    ?.packageName
            }.getOrNull() ?: return

            if (topPkg == lastPackage) return
            lastPackage = topPkg
            applyForPackage(topPkg)
            ThermalProfileHelper.applyForPackage(this@RefreshRateService, topPkg)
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
        runCatching {
            ActivityTaskManager.getService().unregisterTaskStackListener(taskListener)
        }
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
            else -> {
                // Restore the active global performance profile's refresh rate range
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
    }
}
