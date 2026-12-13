/*
 * SPDX-FileCopyrightText: 2026 AmethystOS
 * SPDX-License-Identifier: Apache-2.0
 */

package org.amethystos.parts

import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * 3-step Flashlight brightness Quick Settings tile (Off -> Low -> Medium -> High)
 * using Android's native CameraManager torch strength API with graceful fallback
 * to binary torch on HALs that only expose level 1.
 */
class TorchTileService : TileService() {

    private var step = 0 // 0 = off, 1 = low, 2 = medium, 3 = high

    override fun onStartListening() {
        super.onStartListening()
        updateTile()
    }

    override fun onClick() {
        super.onClick()
        val cm = getSystemService(CameraManager::class.java) ?: return
        val camId = findRearFlashCameraId(cm) ?: return
        val maxLevel = getMaxTorchLevel(cm, camId)

        step = if (maxLevel <= 1) {
            if (step == 0) 3 else 0
        } else {
            (step + 1) % 4
        }

        runCatching {
            if (step == 0) {
                cm.setTorchMode(camId, false)
            } else if (maxLevel <= 1) {
                cm.setTorchMode(camId, true)
            } else {
                val target = when (step) {
                    1 -> max(1, (maxLevel * 0.33f).roundToInt())
                    2 -> max(1, (maxLevel * 0.66f).roundToInt())
                    else -> maxLevel
                }
                cm.turnOnTorchWithStrengthLevel(camId, target)
            }
        }
        updateTile()
    }

    private fun findRearFlashCameraId(cm: CameraManager): String? =
        runCatching {
            cm.cameraIdList.firstOrNull { id ->
                val c = cm.getCameraCharacteristics(id)
                c.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK &&
                    c.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
        }.getOrNull()

    private fun getMaxTorchLevel(cm: CameraManager, camId: String): Int =
        runCatching {
            cm.getCameraCharacteristics(camId)
                .get(CameraCharacteristics.FLASH_INFO_STRENGTH_MAXIMUM_LEVEL) ?: 1
        }.getOrDefault(1)

    private fun updateTile() {
        val tile = qsTile ?: return
        tile.label = getString(R.string.torch_tile_label)
        tile.subtitle = when (step) {
            1 -> getString(R.string.torch_level_low)
            2 -> getString(R.string.torch_level_medium)
            3 -> getString(R.string.torch_level_high)
            else -> getString(R.string.torch_level_off)
        }
        tile.state = if (step == 0) Tile.STATE_INACTIVE else Tile.STATE_ACTIVE
        tile.updateTile()
    }
}
