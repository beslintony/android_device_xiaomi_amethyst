/*
 * SPDX-FileCopyrightText: 2026 AmethystOS
 * SPDX-License-Identifier: Apache-2.0
 */

package org.amethystos.parts

import android.content.Context
import android.hardware.ConsumerIrManager
import android.hardware.Sensor
import android.hardware.SensorManager
import android.os.VibratorManager
import java.io.File

/**
 * Reports verified amethyst hardware & sensor capabilities (OLED panel ID,
 * ultrasound proximity HAL, IR blaster, and linear-motor amplitude haptics).
 */
object HardwareInfoHelper {

    fun readSummary(context: Context): String {
        val panel = runCatching {
            File("/sys/class/mi_display/disp-DSI-0/panel_info")
                .readText()
                .trim()
                .replace("panel_name=", "")
                .ifEmpty { null }
        }.getOrNull() ?: "AMOLED 120 Hz"

        val sm = context.getSystemService(SensorManager::class.java)
        val proxName = sm?.getDefaultSensor(Sensor.TYPE_PROXIMITY)?.name ?: "n/a"

        val hasIr = runCatching {
            context.getSystemService(ConsumerIrManager::class.java)?.hasIrEmitter() == true
        }.getOrDefault(false)

        val haptics = runCatching {
            val vib = context.getSystemService(VibratorManager::class.java)?.defaultVibrator
            when {
                vib == null || !vib.hasVibrator() -> "None"
                vib.hasAmplitudeControl() -> "Linear (amplitude)"
                else -> "Standard"
            }
        }.getOrDefault("n/a")

        return "Panel: $panel\nProximity: $proxName\nIR Blaster: ${if (hasIr) "Ready" else "Unavailable"} • Haptics: $haptics"
    }
}
