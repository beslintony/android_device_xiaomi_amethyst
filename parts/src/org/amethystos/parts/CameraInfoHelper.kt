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
 * (lens facing, focal length, aperture, megapixels, RAW & OIS capabilities).
 */
object CameraInfoHelper {

    fun readSensorSummary(context: Context): String {
        val cm = context.getSystemService(CameraManager::class.java) ?: return "Camera service unavailable"
        val ids = runCatching { cm.cameraIdList }.getOrNull() ?: return "Unable to query sensors"
        if (ids.isEmpty()) return "No Camera2 sensors reported"

        val lines = mutableListOf<String>()
        for (id in ids.take(6)) {
            val chars = runCatching { cm.getCameraCharacteristics(id) }.getOrNull() ?: continue
            val facing = when (chars.get(CameraCharacteristics.LENS_FACING)) {
                CameraCharacteristics.LENS_FACING_BACK -> "Rear"
                CameraCharacteristics.LENS_FACING_FRONT -> "Front"
                else -> "Ext"
            }
            val pixelArray = chars.get(CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE)
            val mp = if (pixelArray != null) {
                val rawMp = (pixelArray.width.toDouble() * pixelArray.height.toDouble()) / 1_000_000.0
                if (rawMp >= 10.0) "${rawMp.roundToInt()} MP" else String.format("%.1f MP", rawMp)
            } else {
                "? MP"
            }
            val aperture = chars.get(CameraCharacteristics.LENS_INFO_AVAILABLE_APERTURES)
                ?.firstOrNull()
                ?.let { String.format("f/%.1f", it) }
            val focal = chars.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)
                ?.firstOrNull()
                ?.let { String.format("%.1fmm", it) }
            val caps = chars.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES) ?: IntArray(0)
            val flags = mutableListOf<String>()
            if (CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_RAW in caps) flags.add("RAW")
            val oisModes = chars.get(CameraCharacteristics.LENS_INFO_AVAILABLE_OPTICAL_STABILIZATION) ?: IntArray(0)
            if (CameraCharacteristics.LENS_OPTICAL_STABILIZATION_MODE_ON in oisModes) flags.add("OIS")

            val details = listOfNotNull(mp, aperture, focal, flags.takeIf { it.isNotEmpty() }?.joinToString("/"))
                .joinToString(" · ")
            lines.add("ID $id ($facing): $details")
        }
        return if (lines.isEmpty()) "No readable sensors" else lines.joinToString("\n")
    }
}
