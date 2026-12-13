/*
 * SPDX-FileCopyrightText: 2026 AmethystOS
 * SPDX-License-Identifier: Apache-2.0
 */

package org.amethystos.parts

import android.content.Intent
import android.graphics.drawable.Drawable
import android.os.Bundle
import androidx.preference.ListPreference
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

class PerAppRefreshFragment : BaseAmethystPreferenceFragment() {

    override val titleResId: Int = R.string.display_per_app_rr_picker_title

    private data class AppEntry(val pkg: String, val label: CharSequence, val icon: Drawable)

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        val ctx = requireContext()
        val screen = preferenceManager.createPreferenceScreen(ctx)
        preferenceScreen = screen

        val entries = arrayOf(
            getString(R.string.rr_mode_auto),
            getString(R.string.rr_mode_60),
            getString(R.string.rr_mode_120),
        )
        val values = arrayOf("0", "60", "120")

        runAsync(
            work = {
                val pm = ctx.packageManager
                val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                pm.queryIntentActivities(launcherIntent, 0)
                    .distinctBy { it.activityInfo.packageName }
                    .map { info ->
                        AppEntry(
                            pkg = info.activityInfo.packageName,
                            label = info.loadLabel(pm),
                            icon = info.loadIcon(pm),
                        )
                    }
                    .sortedBy { it.label.toString().lowercase() }
            },
            onUi = { apps ->
                val activeCtx = context ?: return@runAsync
                for (app in apps) {
                    val pref = ListPreference(activeCtx).apply {
                        key = "rr_${app.pkg}"
                        title = app.label
                        icon = app.icon
                        this.entries = entries
                        entryValues = values
                        value = PerAppRefreshStore.getModeForPackage(activeCtx, app.pkg).toString()
                        summary = "%s"
                        setOnPreferenceChangeListener { _, newValue ->
                            val mode = (newValue as String).toIntOrNull() ?: PerAppRefreshStore.MODE_AUTO
                            PerAppRefreshStore.setModeForPackage(activeCtx, app.pkg, mode)
                            true
                        }
                    }
                    screen.addPreference(pref)
                }
            },
        )
    }
}
