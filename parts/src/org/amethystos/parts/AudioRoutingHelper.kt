/*
 * SPDX-FileCopyrightText: 2026 AmethystOS
 * SPDX-License-Identifier: Apache-2.0
 */

package org.amethystos.parts

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager

object AudioRoutingHelper {

    fun activeOutputSummary(context: Context): String {
        val am = context.getSystemService(AudioManager::class.java) ?: return "Speaker"
        val outputs = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        return when {
            outputs.any {
                it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                    it.type == AudioDeviceInfo.TYPE_BLE_HEADSET ||
                    it.type == AudioDeviceInfo.TYPE_BLE_SPEAKER
            } -> "Bluetooth audio (ViPER recommended)"
            outputs.any {
                it.type == AudioDeviceInfo.TYPE_USB_HEADSET ||
                    it.type == AudioDeviceInfo.TYPE_USB_DEVICE ||
                    it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                    it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES
            } -> "Wired USB-C / headphones (ViPER recommended)"
            else -> "Built-in stereo speakers (Dolby recommended)"
        }
    }
}
