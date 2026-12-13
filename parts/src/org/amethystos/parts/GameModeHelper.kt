/*
 * SPDX-FileCopyrightText: 2026 AmethystOS
 * SPDX-License-Identifier: Apache-2.0
 */

package org.amethystos.parts

import android.app.NotificationManager
import android.content.Context
import android.content.pm.ApplicationInfo

/**
 * Opt-in Game Mode helper: when a CATEGORY_GAME app enters the foreground,
 * enables Do Not Disturb (priority-only, silencing heads-up distractions) and
 * restores the user's previous DND filter when leaving the game.
 *
 * Works alongside ThermalProfileHelper (sconfig 9) inside the zero-polling
 * RefreshRateService TaskStackListener.
 */
object GameModeHelper {

    private const val PREFS_NAME = "amethyst_game_mode"
    private const val KEY_ENABLED = "enabled"

    private var inGameSession = false
    private var previousInterruptionFilter = NotificationManager.INTERRUPTION_FILTER_ALL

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
        if (!enabled) restoreIfActive(context)
    }

    fun onForegroundPackageChanged(context: Context, packageName: String) {
        if (!isEnabled(context)) {
            restoreIfActive(context)
            return
        }
        val isGame = runCatching {
            context.packageManager.getApplicationInfo(packageName, 0).category ==
                ApplicationInfo.CATEGORY_GAME
        }.getOrDefault(false)

        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        if (isGame && !inGameSession) {
            previousInterruptionFilter = nm.currentInterruptionFilter
            if (previousInterruptionFilter == NotificationManager.INTERRUPTION_FILTER_ALL) {
                runCatching {
                    nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY)
                }
            }
            inGameSession = true
        } else if (!isGame && inGameSession) {
            restoreIfActive(context)
        }
    }

    fun restoreIfActive(context: Context) {
        if (!inGameSession) return
        inGameSession = false
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        runCatching { nm.setInterruptionFilter(previousInterruptionFilter) }
    }
}
