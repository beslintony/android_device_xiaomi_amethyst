/*
 * SPDX-FileCopyrightText: 2026 AmethystOS
 * SPDX-License-Identifier: Apache-2.0
 */

package org.amethystos.parts

import android.content.Context
import android.content.IntentFilter
import android.hardware.display.DisplayManager
import android.os.BatteryManager
import android.view.Display
import java.io.File
import kotlin.math.roundToInt

object SystemTelemetry {

    fun readSummary(context: Context): String {
        val cpu = listOf(0, 4, 7).mapNotNull { policy ->
            readInt("/sys/devices/system/cpu/cpufreq/policy$policy/scaling_cur_freq")
                ?.let { "${it / 1000} MHz" }
        }.joinToString(" / ").ifEmpty { "n/a" }

        val gpu = readText("/sys/class/kgsl/kgsl-3d0/gpu_busy_percentage")
            ?.trim()
            ?.ifEmpty { null }
            ?: "n/a"

        val batteryIntent = context.registerReceiver(null, IntentFilter(android.content.Intent.ACTION_BATTERY_CHANGED))
        val tempTenths = batteryIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1) ?: -1
        val batteryTemp = if (tempTenths > 0) String.format("%.1f°C", tempTenths / 10.0f) else "n/a"
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val pct = if (level >= 0 && scale > 0) "${(level * 100) / scale}%" else "n/a"
        val voltageMv = batteryIntent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, -1) ?: -1
        val voltage = if (voltageMv > 0) "${voltageMv} mV" else "n/a"
        val health = when (batteryIntent?.getIntExtra(BatteryManager.EXTRA_HEALTH, -1)) {
            BatteryManager.BATTERY_HEALTH_GOOD -> "Good"
            BatteryManager.BATTERY_HEALTH_OVERHEAT -> "Overheat"
            BatteryManager.BATTERY_HEALTH_COLD -> "Cold"
            BatteryManager.BATTERY_HEALTH_DEAD -> "Dead"
            BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> "Over-voltage"
            else -> "Unknown"
        }

        val thermalSconfig = readInt("/sys/class/thermal/thermal_message/sconfig")
        val thermalLabel = when (thermalSconfig) {
            0 -> "Balanced (0)"
            9 -> "Performance (9)"
            12 -> "Camera (12)"
            13 -> "Dialer (13)"
            14 -> "Video (14)"
            20 -> "Battery (20)"
            null -> "n/a"
            else -> "Custom ($thermalSconfig)"
        }

        val liveHz = runCatching {
            val dm = context.getSystemService(DisplayManager::class.java)
            val rate = dm?.getDisplay(Display.DEFAULT_DISPLAY)?.mode?.refreshRate ?: 0f
            if (rate > 0f) "${rate.roundToInt()} Hz" else null
        }.getOrNull() ?: "n/a"

        return "CPU: $cpu\nGPU: $gpu • Panel: $liveHz • Thermal: $thermalLabel\nBattery: $pct • $batteryTemp • $voltage • Health: $health"
    }

    private fun readInt(path: String): Int? =
        readText(path)?.trim()?.toIntOrNull()

    private fun readText(path: String): String? =
        runCatching { File(path).readText() }.getOrNull()
}
