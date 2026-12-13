/*
 * SPDX-FileCopyrightText: 2026 AmethystOS
 * SPDX-License-Identifier: Apache-2.0
 */

package org.amethystos.parts

import android.content.Context
import android.os.PowerManager
import android.os.SystemProperties
import android.provider.Settings

object PerformanceProfileManager {
    const val PROFILE_BATTERY = "battery"
    const val PROFILE_BALANCED = "balanced"
    const val PROFILE_PERFORMANCE = "performance"

    private const val PROP_PERF_PROFILE = "persist.amethystos.perf_profile"

    fun getCurrentProfile(): String =
        when (SystemProperties.get(PROP_PERF_PROFILE, PROFILE_BALANCED)) {
            PROFILE_BATTERY -> PROFILE_BATTERY
            PROFILE_PERFORMANCE -> PROFILE_PERFORMANCE
            else -> PROFILE_BALANCED
        }

    fun nextProfile(current: String): String =
        when (current) {
            PROFILE_BATTERY -> PROFILE_BALANCED
            PROFILE_BALANCED -> PROFILE_PERFORMANCE
            else -> PROFILE_BATTERY
        }

    /**
     * Re-applies WALT/mi_thermald system properties at boot without overriding
     * the user's explicit display refresh rate preference.
     */
    fun restoreBootProfile(context: Context) {
        val normalized = getCurrentProfile()
        // Force a property-change edge so init.amethystos.rc always applies WALT + mi_thermald after reboot
        runCatching {
            SystemProperties.set(PROP_PERF_PROFILE, "boot")
            SystemProperties.set(PROP_PERF_PROFILE, normalized)
        }
        ThermalProfileHelper.restoreGlobalDefault()

        // One-time migration: clear the old 0.6.0 Performance profile's pinned
        // 120 Hz floor after OTA without overriding future user choices.
        val prefs = context.getSharedPreferences("amethyst_migrations", Context.MODE_PRIVATE)
        if (!prefs.getBoolean("min_refresh_floor_v1", false)) {
            val cr = context.contentResolver
            if (Settings.System.getFloat(cr, "min_refresh_rate", 0.0f) >= 120.0f) {
                Settings.System.putFloat(cr, "min_refresh_rate", 0.0f)
            }
            prefs.edit().putBoolean("min_refresh_floor_v1", true).apply()
        }
    }

    fun applyProfile(context: Context, profile: String) {
        val normalized = when (profile) {
            PROFILE_BATTERY, PROFILE_PERFORMANCE -> profile
            else -> PROFILE_BALANCED
        }
        runCatching { SystemProperties.set(PROP_PERF_PROFILE, normalized) }
        ThermalProfileHelper.restoreGlobalDefault()

        val cr = context.contentResolver
        val pm = context.getSystemService(PowerManager::class.java)

        when (normalized) {
            PROFILE_BATTERY -> {
                Settings.System.putFloat(cr, "peak_refresh_rate", 60.0f)
                Settings.System.putFloat(cr, "min_refresh_rate", 0.0f)
                runCatching { pm?.setPowerSaveModeEnabled(true) }
            }
            PROFILE_BALANCED -> {
                Settings.System.putFloat(cr, "peak_refresh_rate", 120.0f)
                Settings.System.putFloat(cr, "min_refresh_rate", 0.0f)
                runCatching { pm?.setPowerSaveModeEnabled(false) }
            }
            PROFILE_PERFORMANCE -> {
                Settings.System.putFloat(cr, "peak_refresh_rate", 120.0f)
                // Keep 120 Hz on interaction, but let SurfaceFlinger idle down to 60 Hz.
                Settings.System.putFloat(cr, "min_refresh_rate", 0.0f)
                runCatching { pm?.setPowerSaveModeEnabled(false) }
            }
        }
    }

    fun labelResFor(profile: String): Int =
        when (profile) {
            PROFILE_BATTERY -> R.string.perf_profile_battery
            PROFILE_PERFORMANCE -> R.string.perf_profile_performance
            else -> R.string.perf_profile_balanced
        }
}
