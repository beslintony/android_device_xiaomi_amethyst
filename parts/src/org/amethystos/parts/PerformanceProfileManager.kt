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
    private const val PROP_LOW_POWER_HINT = "vendor.amethystos.perf_profile"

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

    fun applyProfile(context: Context, profile: String) {
        val normalized = when (profile) {
            PROFILE_BATTERY, PROFILE_PERFORMANCE -> profile
            else -> PROFILE_BALANCED
        }
        SystemProperties.set(PROP_PERF_PROFILE, normalized)
        runCatching { SystemProperties.set(PROP_LOW_POWER_HINT, normalized) }

        val cr = context.contentResolver
        val pm = context.getSystemService(PowerManager::class.java)

        when (normalized) {
            PROFILE_BATTERY -> {
                Settings.System.putFloat(cr, "peak_refresh_rate", 60.0f)
                Settings.System.putFloat(cr, "min_refresh_rate", 60.0f)
                pm?.setPowerSaveModeEnabled(true)
            }
            PROFILE_BALANCED -> {
                Settings.System.putFloat(cr, "peak_refresh_rate", 120.0f)
                Settings.System.putFloat(cr, "min_refresh_rate", 60.0f)
                pm?.setPowerSaveModeEnabled(false)
            }
            PROFILE_PERFORMANCE -> {
                Settings.System.putFloat(cr, "peak_refresh_rate", 120.0f)
                Settings.System.putFloat(cr, "min_refresh_rate", 120.0f)
                pm?.setPowerSaveModeEnabled(false)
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
