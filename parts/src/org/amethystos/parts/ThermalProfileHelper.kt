/*
 * SPDX-FileCopyrightText: 2026 AmethystOS
 * SPDX-License-Identifier: Apache-2.0
 */

package org.amethystos.parts

import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.SystemProperties

/**
 * Maps foreground apps to Xiaomi mi_thermald sconfig thermal profiles using
 * Android's standard ApplicationInfo.category (zero hardcoded game lists).
 *
 * IDs verified against the stock Global thermal configuration selection
 * (see docs/audits/2026-12-14/THERMAL-REVERSE-ENGINEERING.md). Only IDs
 * whose thermal-gl-*.conf actually ships in ODM are used; the previously
 * used 9/12/13/20 have no config file on Global stock and silently fell
 * back to the boot config:
 *   0  = Balanced / normal (default)
 *   5  = Phone / calls (coolest CPU caps)
 *   7  = Class0 (cool envelope, used for the Battery profile)
 *   11 = Video (earlier, deeper CPU caps than normal)
 *   15 = Camera (GPU pwrlevel floor for sustained recording)
 *   19 = MGame (sustained gaming envelope, caps only above 44C virtual)
 */
object ThermalProfileHelper {

    private const val PROP_THERMAL_SCONFIG = "persist.amethystos.thermal_sconfig"

    private val CAMERA_PACKAGES = setOf(
        "org.lineageos.aperture",
        "com.android.camera",
        "com.android.camera2",
    )

    private val DIALER_PACKAGES = setOf(
        "com.android.dialer",
        "com.google.android.dialer",
    )

    // Stock sconfig 8 (youtube) has no thermal-gl-youtube.conf on Global
    // firmware, so YouTube maps to the existing video config (11) instead.
    private val VIDEO_PACKAGES = setOf(
        "com.google.android.youtube",
    )

    fun applyForPackage(context: Context, packageName: String) {
        val globalProfile = PerformanceProfileManager.getCurrentProfile()
        val sconfig = when {
            packageName in CAMERA_PACKAGES -> "15"
            packageName in DIALER_PACKAGES -> "5"
            packageName in VIDEO_PACKAGES -> "11"
            else -> {
                val category = runCatching {
                    context.packageManager.getApplicationInfo(packageName, 0).category
                }.getOrDefault(ApplicationInfo.CATEGORY_UNDEFINED)
                when (category) {
                    ApplicationInfo.CATEGORY_GAME -> "19"
                    ApplicationInfo.CATEGORY_VIDEO -> "11"
                    else -> defaultForGlobalProfile(globalProfile)
                }
            }
        }
        if (SystemProperties.get(PROP_THERMAL_SCONFIG, "") != sconfig) {
            runCatching { SystemProperties.set(PROP_THERMAL_SCONFIG, sconfig) }
        }
    }

    fun restoreGlobalDefault() {
        val sconfig = defaultForGlobalProfile(PerformanceProfileManager.getCurrentProfile())
        if (SystemProperties.get(PROP_THERMAL_SCONFIG, "") != sconfig) {
            runCatching { SystemProperties.set(PROP_THERMAL_SCONFIG, sconfig) }
        }
    }

    private fun defaultForGlobalProfile(profile: String): String =
        when (profile) {
            PerformanceProfileManager.PROFILE_BATTERY -> "7"
            PerformanceProfileManager.PROFILE_PERFORMANCE -> "19"
            else -> "0"
        }
}
