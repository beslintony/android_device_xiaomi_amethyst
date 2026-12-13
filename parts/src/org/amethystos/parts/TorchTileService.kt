/*
 * SPDX-FileCopyrightText: 2026 AmethystOS
 * SPDX-License-Identifier: Apache-2.0
 */

package org.amethystos.parts

import android.hardware.camera2.CameraAccessException
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Handler
import android.os.Looper
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Hardware-synchronized Flashlight Quick Settings tile backed by CameraManager.TorchCallback.
 * Tracks real hardware torch state across TileService unbind/rebind cycles, detects whether
 * the Qualcomm HAL actually changes torch strength (read-back verified), and falls back cleanly
 * to reliable binary On/Off when strength stepping is unsupported.
 */
class TorchTileService : TileService() {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var rearCamId: String? = null
    private var maxLevel = 1
    private var strengthSupported = false
    private var torchOn = false
    private var unavailable = false
    private var currentStep = 0 // 0=off, 1=low, 2=medium, 3=high
    private var callbackRegistered = false

    private val torchCallback = object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
            if (cameraId != rearCamId) return
            unavailable = false
            torchOn = enabled
            if (!enabled) {
                currentStep = 0
            } else if (currentStep == 0) {
                currentStep = if (strengthSupported) 1 else 3
            }
            updateTile()
        }

        override fun onTorchModeUnavailable(cameraId: String) {
            if (cameraId != rearCamId) return
            unavailable = true
            torchOn = false
            currentStep = 0
            updateTile()
        }

        override fun onTorchStrengthLevelChanged(cameraId: String, newStrengthLevel: Int) {
            if (cameraId != rearCamId || !torchOn || !strengthSupported) return
            currentStep = stepForStrength(newStrengthLevel)
            updateTile()
        }
    }

    override fun onStartListening() {
        super.onStartListening()
        val cm = getSystemService(CameraManager::class.java) ?: return
        rearCamId = findRearFlashCameraId(cm)
        val camId = rearCamId
        if (camId != null) {
            maxLevel = getMaxTorchLevel(cm, camId)
            strengthSupported = maxLevel > 1
            if (!callbackRegistered) {
                runCatching {
                    cm.registerTorchCallback(torchCallback, mainHandler)
                    callbackRegistered = true
                }
            }
        }
        updateTile()
    }

    override fun onStopListening() {
        val cm = getSystemService(CameraManager::class.java)
        if (callbackRegistered && cm != null) {
            runCatching { cm.unregisterTorchCallback(torchCallback) }
            callbackRegistered = false
        }
        super.onStopListening()
    }

    override fun onClick() {
        super.onClick()
        val cm = getSystemService(CameraManager::class.java) ?: return
        val camId = rearCamId ?: findRearFlashCameraId(cm) ?: return
        rearCamId = camId
        if (unavailable) {
            updateTile()
            return
        }

        try {
            if (!torchOn) {
                if (strengthSupported) {
                    val lowTarget = levelForStep(1)
                    cm.turnOnTorchWithStrengthLevel(camId, lowTarget)
                    val actual = runCatching { cm.getTorchStrengthLevel(camId) }.getOrDefault(maxLevel)
                    if (actual != lowTarget && lowTarget < maxLevel) {
                        // HAL ignores strength levels and drives a fixed brightness
                        strengthSupported = false
                        currentStep = 3
                    } else {
                        currentStep = 1
                    }
                } else {
                    cm.setTorchMode(camId, true)
                    currentStep = 3
                }
                torchOn = true
            } else if (!strengthSupported || currentStep >= 3) {
                cm.setTorchMode(camId, false)
                torchOn = false
                currentStep = 0
            } else {
                val nextStep = currentStep + 1
                val target = levelForStep(nextStep)
                cm.turnOnTorchWithStrengthLevel(camId, target)
                currentStep = nextStep
            }
        } catch (_: CameraAccessException) {
            unavailable = true
            torchOn = false
            currentStep = 0
        } catch (_: IllegalArgumentException) {
            // Fallback to clean off/on toggle if strength level is rejected by HAL
            strengthSupported = false
            val targetOn = !torchOn
            if (runCatching { cm.setTorchMode(camId, targetOn) }.isSuccess) {
                torchOn = targetOn
                currentStep = if (targetOn) 3 else 0
            }
        }
        updateTile()
    }

    private fun levelForStep(step: Int): Int = when (step) {
        1 -> max(1, (maxLevel * 0.33f).roundToInt())
        2 -> max(1, (maxLevel * 0.66f).roundToInt())
        else -> maxLevel
    }

    private fun stepForStrength(level: Int): Int {
        if (maxLevel <= 1) return 3
        val ratio = level.toFloat() / maxLevel.toFloat()
        return when {
            ratio <= 0.45f -> 1
            ratio <= 0.80f -> 2
            else -> 3
        }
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
        if (unavailable) {
            tile.state = Tile.STATE_UNAVAILABLE
            tile.subtitle = getString(R.string.torch_level_off)
        } else if (!torchOn) {
            tile.state = Tile.STATE_INACTIVE
            tile.subtitle = getString(R.string.torch_level_off)
        } else {
            tile.state = Tile.STATE_ACTIVE
            tile.subtitle = if (!strengthSupported) {
                getString(R.string.torch_level_high)
            } else {
                when (currentStep) {
                    1 -> getString(R.string.torch_level_low)
                    2 -> getString(R.string.torch_level_medium)
                    else -> getString(R.string.torch_level_high)
                }
            }
        }
        tile.updateTile()
    }
}
