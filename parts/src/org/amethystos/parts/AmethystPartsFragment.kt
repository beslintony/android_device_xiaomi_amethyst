/*
 * SPDX-FileCopyrightText: 2026 AmethystOS
 * SPDX-License-Identifier: Apache-2.0
 */

package org.amethystos.parts

import android.os.Bundle
import android.os.SystemProperties
import androidx.fragment.app.Fragment
import androidx.preference.Preference

/**
 * Root AmethystOS settings hub inside Settings -> System -> AmethystOS.
 * Uses pure Material 3 Expressive preference rows opening dedicated sub-screens.
 */
class AmethystPartsFragment : BaseAmethystPreferenceFragment() {

    override val titleResId: Int = R.string.amethyst_parts_title

    override fun onResume() {
        super.onResume()
        val ctx = context ?: return
        val profile = PerformanceProfileManager.getCurrentProfile()
        findPreference<Preference>("nav_perf")?.summary =
            getString(PerformanceProfileManager.labelResFor(profile))

        val version = SystemProperties.get("ro.amethystos.version", "0.5.0")
        findPreference<Preference>("nav_about")?.summary =
            getString(R.string.nav_about_summary_fmt, version)

        runAsync(
            work = { AudioRoutingHelper.activeOutputSummary(ctx) },
            onUi = { summary -> findPreference<Preference>("nav_audio")?.summary = summary },
        )
    }

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        setPreferencesFromResource(R.xml.amethyst_parts, rootKey)

        bindNav("nav_perf") { PerfSubFragment() }
        bindNav("nav_display") { DisplaySubFragment() }
        bindNav("nav_audio") { AudioSubFragment() }
        bindNav("nav_privacy") { PrivacySubFragment() }
        bindNav("nav_hardware") { HardwareSubFragment() }
        bindNav("nav_desk") { DeskSubFragment() }
        bindNav("nav_about") { AboutSubFragment() }
    }

    private fun bindNav(key: String, factory: () -> Fragment) {
        findPreference<Preference>(key)?.setOnPreferenceClickListener {
            (activity as? AmethystPartsActivity)?.openSubScreen(factory())
            true
        }
    }
}
