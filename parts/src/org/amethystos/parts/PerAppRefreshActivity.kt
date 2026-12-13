/*
 * SPDX-FileCopyrightText: 2026 AmethystOS
 * SPDX-License-Identifier: Apache-2.0
 */

package org.amethystos.parts

import android.content.Intent
import android.os.Bundle
import androidx.preference.ListPreference
import androidx.preference.PreferenceFragmentCompat
import com.android.settingslib.collapsingtoolbar.CollapsingToolbarBaseActivity

class PerAppRefreshActivity : CollapsingToolbarBaseActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) {
            supportFragmentManager
                .beginTransaction()
                .replace(
                    com.android.settingslib.collapsingtoolbar.R.id.content_frame,
                    PerAppRefreshFragment(),
                )
                .commit()
        }
    }
}

class PerAppRefreshFragment : PreferenceFragmentCompat() {

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        val ctx = requireContext()
        val screen = preferenceManager.createPreferenceScreen(ctx)
        val pm = ctx.packageManager

        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = pm.queryIntentActivities(launcherIntent, 0)
            .distinctBy { it.activityInfo.packageName }
            .sortedBy { it.loadLabel(pm).toString().lowercase() }

        val entries = arrayOf(
            getString(R.string.rr_mode_auto),
            getString(R.string.rr_mode_60),
            getString(R.string.rr_mode_120),
        )
        val values = arrayOf("0", "60", "120")

        for (info in apps) {
            val pkg = info.activityInfo.packageName
            val pref = ListPreference(ctx).apply {
                key = "rr_$pkg"
                title = info.loadLabel(pm)
                icon = info.loadIcon(pm)
                this.entries = entries
                entryValues = values
                value = PerAppRefreshStore.getModeForPackage(ctx, pkg).toString()
                summary = "%s"
                setOnPreferenceChangeListener { _, newValue ->
                    val mode = (newValue as String).toIntOrNull() ?: PerAppRefreshStore.MODE_AUTO
                    PerAppRefreshStore.setModeForPackage(ctx, pkg, mode)
                    true
                }
            }
            screen.addPreference(pref)
        }

        preferenceScreen = screen
    }
}
