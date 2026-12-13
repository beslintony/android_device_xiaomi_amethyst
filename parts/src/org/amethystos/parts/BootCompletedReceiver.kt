/*
 * SPDX-FileCopyrightText: 2026 AmethystOS
 * SPDX-License-Identifier: Apache-2.0
 */

package org.amethystos.parts

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class BootCompletedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            val saved = PerformanceProfileManager.getCurrentProfile()
            PerformanceProfileManager.applyProfile(context, saved)
            if (PerAppRefreshStore.isEnabled(context) || GameModeHelper.isEnabled(context)) {
                runCatching { context.startService(Intent(context, RefreshRateService::class.java)) }
            }
            if (PocketModeService.isEnabled(context)) {
                runCatching { context.startService(Intent(context, PocketModeService::class.java)) }
            }
            if (UsbLockService.isEnabled(context)) {
                runCatching { context.startService(Intent(context, UsbLockService::class.java)) }
            }
        }
    }
}
