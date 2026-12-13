/*
 * SPDX-FileCopyrightText: 2026 AmethystOS
 * SPDX-License-Identifier: Apache-2.0
 */

package org.amethystos.parts

import android.content.Context

/**
 * Stores per-app refresh rate overrides (60 Hz / 120 Hz / auto) so video and
 * reading apps can stay at 60 Hz while scrolling/games stay at 120 Hz.
 */
object PerAppRefreshStore {
    const val MODE_AUTO = 0
    const val MODE_60HZ = 60
    const val MODE_120HZ = 120

    private const val PREFS_NAME = "amethyst_per_app_refresh"
    private const val KEY_ENABLED = "_enabled"

    fun isEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_ENABLED, false)

    fun setEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_ENABLED, enabled).apply()
    }

    fun getModeForPackage(context: Context, packageName: String): Int =
        prefs(context).getInt(packageName, MODE_AUTO)

    fun setModeForPackage(context: Context, packageName: String, mode: Int) {
        prefs(context).edit().putInt(packageName, mode).apply()
    }

    private fun prefs(context: Context) =
        context.createDeviceProtectedStorageContext()
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
}
