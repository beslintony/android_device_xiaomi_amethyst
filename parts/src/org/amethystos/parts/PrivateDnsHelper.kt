/*
 * SPDX-FileCopyrightText: 2026 AmethystOS
 * SPDX-License-Identifier: Apache-2.0
 */

package org.amethystos.parts

import android.content.ContentResolver
import android.provider.Settings

object PrivateDnsHelper {
    const val PRESET_OFF = "off"
    const val PRESET_AUTO = "auto"
    const val PRESET_MULLVAD = "dns.mullvad.net"
    const val PRESET_QUAD9 = "dns.quad9.net"
    const val PRESET_CLOUDFLARE = "one.one.one.one"
    const val PRESET_CUSTOM = "custom"

    fun getCurrentPreset(cr: ContentResolver): String {
        val mode = Settings.Global.getString(cr, "private_dns_mode") ?: "opportunistic"
        val host = Settings.Global.getString(cr, "private_dns_specifier") ?: ""
        return when (mode) {
            "off" -> PRESET_OFF
            "hostname" -> when (host) {
                PRESET_MULLVAD, PRESET_QUAD9, PRESET_CLOUDFLARE -> host
                else -> PRESET_CUSTOM
            }
            else -> PRESET_AUTO
        }
    }

    fun getCustomHost(cr: ContentResolver): String =
        Settings.Global.getString(cr, "private_dns_specifier") ?: ""

    fun applyPreset(cr: ContentResolver, preset: String) {
        when (preset) {
            PRESET_CUSTOM -> return
            PRESET_OFF -> {
                Settings.Global.putString(cr, "private_dns_mode", "off")
            }
            PRESET_AUTO -> {
                Settings.Global.putString(cr, "private_dns_mode", "opportunistic")
            }
            else -> {
                // Write specifier before switching mode so ConnectivityService sees the new host immediately
                Settings.Global.putString(cr, "private_dns_specifier", preset)
                Settings.Global.putString(cr, "private_dns_mode", "hostname")
            }
        }
    }
}
