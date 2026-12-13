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
 * Android's standard ApplicationInfo.category (zero hardcoded game lists):
 *   0  = Balanced (default)
 *   9  = Game (sustained thermal envelope)
 *   12 = Camera (cool 4K recording)
 *   13 = Dialer / calls
 *   14 = Video / streaming
 *   20 = Battery / ultra-cool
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

    fun applyForPackage(context: Context, packageName: String) {
        val globalProfile = PerformanceProfileManager.getCurrentProfile()
        val sconfig = when {
            packageName in CAMERA_PACKAGES -> "12"
            packageName in DIALER_PACKAGES -> "13"
            else -> {
                val category = runCatching {
                    context.packageManager.getApplicationInfo(packageName, 0).category
                }.getOrDefault(ApplicationInfo.CATEGORY_UNDEFINED)
                when (category) {
                    ApplicationInfo.CATEGORY_GAME -> "9"
                    ApplicationInfo.CATEGORY_VIDEO -> "14"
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
            PerformanceProfileManager.PROFILE_BATTERY -> "20"
            PerformanceProfileManager.PROFILE_PERFORMANCE -> "9"
            else -> "0"
        }
}
