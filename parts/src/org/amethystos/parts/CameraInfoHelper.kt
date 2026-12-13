/*
 * SPDX-FileCopyrightText: 2026 AmethystOS
 * SPDX-License-Identifier: Apache-2.0
 */

package org.amethystos.parts

import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import kotlin.math.roundToInt

/**
 * Reads live Camera2 hardware characteristics directly from the device HAL
 * (lens facing, focal length, aperture, megapixels, RAW & OIS capabilities),
 * filtering out internal SYSTEM_CAMERA and logical multi-camera wrappers.
 */
object CameraInfoHelper {

    fun readSensorSummary(context: Context): String {
        val cm = context.getSystemService(CameraManager::class.java) ?: return "Camera service unavailable"
        val ids = runCatching { cm.cameraIdList }.getOrNull() ?: return "Unable to query sensors"
        if (ids.isEmpty()) return "No Camera2 sensors reported"

        val lines = mutableListOf<String>()
        for (id in ids) {
            val chars = runCatching { cm.getCameraCharacteristics(id) }.getOrNull() ?: continue
            val caps = chars.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES) ?: IntArray(0)
            // Skip Xiaomi internal SYSTEM_CAMERA (ID 5/6) and logical multi-cam wrapper (ID 4)
            if (CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_SYSTEM_CAMERA in caps) continue
            if (CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_LOGICAL_MULTI_CAMERA in caps && id != "0") continue

            val facing = when (chars.get(CameraCharacteristics.LENS_FACING)) {
                CameraCharacteristics.LENS_FACING_BACK -> "Rear"
                CameraCharacteristics.LENS_FACING_FRONT -> "Front"
                else -> continue
            }
            val pixelArray = chars.get(CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE)
            val rawMp = if (pixelArray != null) {
                (pixelArray.width.toDouble() * pixelArray.height.toDouble()) / 1_000_000.0
            } else {
                0.0
            }
            val mp = when {
                rawMp >= 10.0 -> "${rawMp.roundToInt()} MP"
                rawMp > 0.0 -> String.format("%.1f MP", rawMp)
                else -> "? MP"
            }
            val aperture = chars.get(CameraCharacteristics.LENS_INFO_AVAILABLE_APERTURES)
                ?.firstOrNull()
                ?.let { String.format("f/%.1f", it) }
            val focalVal = chars.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)?.firstOrNull()
            val focal = focalVal?.let { String.format("%.1fmm", it) }

            val flags = mutableListOf<String>()
            if (CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_RAW in caps) flags.add("RAW")
            val oisModes = chars.get(CameraCharacteristics.LENS_INFO_AVAILABLE_OPTICAL_STABILIZATION) ?: IntArray(0)
            if (CameraCharacteristics.LENS_OPTICAL_STABILIZATION_MODE_ON in oisModes) flags.add("OIS")

            // Check Macro MP before Ultrawide focal length (amethyst Macro is 2.0mm / 1.9 MP)
            val role = when {
                facing == "Front" -> "Front"
                id == "0" -> "Main"
                rawMp in 0.1..4.5 -> "Macro"
                focalVal != null && focalVal < 2.5f -> "Ultrawide"
                focalVal != null && focalVal >= 6.0f -> "Telephoto"
                else -> facing
            }
            val details = listOfNotNull(mp, aperture, focal, flags.takeIf { it.isNotEmpty() }?.joinToString("/"))
                .joinToString(" · ")
            lines.add("ID $id ($role): $details")
        }
        return if (lines.isEmpty()) "No readable sensors" else lines.joinToString("\n")
    }
}
