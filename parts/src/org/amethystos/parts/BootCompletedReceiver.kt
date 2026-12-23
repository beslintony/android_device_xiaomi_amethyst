/*
 * SPDX-FileCopyrightText: 2026 AmethystOS
 * SPDX-License-Identifier: Apache-2.0
 */

package org.amethystos.parts

import android.Manifest
import android.app.AppOpsManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Process

class BootCompletedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            grantLauncherSearchAccess(context)
            PerformanceProfileManager.restoreBootProfile(context)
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

    /**
     * Lets the system launcher search local files from MediaStore. The app-op is the same
     * "All files access" grant Files uses; runtime media permissions cover fresh installs and
     * upgrades where default-permission grants may not have been reapplied yet.
     */
    private fun grantLauncherSearchAccess(context: Context) {
        val pkg = "com.android.launcher3"
        val pm = context.packageManager
        val appInfo = runCatching { pm.getApplicationInfo(pkg, 0) }.getOrNull() ?: return
        context.getSystemService(AppOpsManager::class.java)?.let { appOps ->
            runCatching {
                val current = appOps.unsafeCheckOpNoThrow(
                    AppOpsManager.OPSTR_MANAGE_EXTERNAL_STORAGE,
                    appInfo.uid,
                    pkg,
                )
                if (current != AppOpsManager.MODE_ALLOWED) {
                    appOps.setMode(
                        AppOpsManager.OPSTR_MANAGE_EXTERNAL_STORAGE,
                        appInfo.uid,
                        pkg,
                        AppOpsManager.MODE_ALLOWED,
                    )
                }
            }
        }
        val permissions = arrayOf(
            Manifest.permission.READ_MEDIA_IMAGES,
            Manifest.permission.READ_MEDIA_VIDEO,
            Manifest.permission.READ_MEDIA_AUDIO,
        )
        for (permission in permissions) {
            runCatching { pm.grantRuntimePermission(pkg, permission, Process.myUserHandle()) }
        }
    }
}
