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
 * enables Do Not Disturb (alarms-only, silencing notifications) and restores
 * the user's previous DND filter when leaving the game unless the user changed
 * DND manually during the session.
 */
object GameModeHelper {

    private const val PREFS_NAME = "amethyst_game_mode"
    private const val KEY_ENABLED = "enabled"

    private var inGameSession = false
    private var appliedByGameMode = false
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
            appliedByGameMode = false
            if (previousInterruptionFilter == NotificationManager.INTERRUPTION_FILTER_ALL) {
                runCatching {
                    nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALARMS)
                    appliedByGameMode = true
                }
            }
            inGameSession = true
        } else if (!isGame && inGameSession) {
            restoreIfActive(context)
        }
    }

    fun restoreIfActive(context: Context) {
        if (!inGameSession) return
        val shouldRestore = appliedByGameMode
        inGameSession = false
        appliedByGameMode = false
        if (!shouldRestore) return
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        // Only restore if the user didn't manually change DND during gameplay
        if (nm.currentInterruptionFilter == NotificationManager.INTERRUPTION_FILTER_ALARMS) {
            runCatching { nm.setInterruptionFilter(previousInterruptionFilter) }
        }
    }
}
