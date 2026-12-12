/*
 * SPDX-FileCopyrightText: 2026 AmethystOS
 * SPDX-License-Identifier: Apache-2.0
 */

package org.amethystos.parts

import android.content.Intent
import android.os.Bundle
import android.os.SystemProperties
import android.provider.Settings
import androidx.preference.ListPreference
import androidx.preference.Preference
import androidx.preference.PreferenceFragmentCompat
import androidx.preference.SwitchPreferenceCompat
import java.io.File

class AmethystPartsFragment : PreferenceFragmentCompat() {

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        setPreferencesFromResource(R.xml.amethyst_parts, rootKey)

        val perfPref = findPreference<ListPreference>("amethyst_perf_profile")
        val currentProfile = PerformanceProfileManager.getCurrentProfile()
        perfPref?.value = currentProfile
        perfPref?.setOnPreferenceChangeListener { _, newValue ->
            val profile = newValue as String
            PerformanceProfileManager.applyProfile(requireContext(), profile)
            true
        }

        findPreference<Preference>("amethyst_perf_telemetry")?.summary =
            SystemTelemetry.readSummary(requireContext())

        bindAction("amethyst_charging_control", Intent("org.lineageos.lineageparts.CHARGING_CONTROL_SETTINGS"))
        bindPackageLauncher("amethyst_audio_dolby", "com.dolby.daxappui")
        bindPackageLauncher("amethyst_audio_viper", "com.pittvandewitt.viperfx")

        val cr = requireContext().contentResolver
        val deskPref = findPreference<SwitchPreferenceCompat>("amethyst_desk_windowing")
        val freeformOn = Settings.Global.getInt(cr, "enable_freeform_support", 0) == 1
        val extDesktopOn = Settings.Global.getInt(cr, "force_desktop_mode_on_external_displays", 0) == 1
        deskPref?.isChecked = freeformOn && extDesktopOn
        deskPref?.setOnPreferenceChangeListener { _, newValue ->
            val enabled = if (newValue as Boolean) 1 else 0
            Settings.Global.putInt(cr, "enable_freeform_support", enabled)
            Settings.Global.putInt(cr, "force_desktop_mode_on_external_displays", enabled)
            true
        }

        bindAction("amethyst_desk_cast", Intent(Settings.ACTION_CAST_SETTINGS))

        val version = SystemProperties.get("ro.amethystos.version", "0.1.0")
        val channel = SystemProperties.get("ro.amethystos.channel", "UNOFFICIAL")
        findPreference<Preference>("amethyst_about_version")?.summary = "$version ($channel)"
        findPreference<Preference>("amethyst_about_build")?.summary =
            SystemProperties.get("ro.lineage.display.version", "LineageOS 24.0")
        findPreference<Preference>("amethyst_about_kernel")?.summary = readKernelVersion()
    }

    private fun bindAction(key: String, intent: Intent) {
        val pref = findPreference<Preference>(key) ?: return
        val pm = requireContext().packageManager
        if (intent.resolveActivity(pm) == null) {
            pref.isVisible = false
            return
        }
        pref.setOnPreferenceClickListener {
            startActivity(intent)
            true
        }
    }

    private fun bindPackageLauncher(key: String, packageName: String) {
        val pref = findPreference<Preference>(key) ?: return
        val launchIntent = requireContext().packageManager.getLaunchIntentForPackage(packageName)
        if (launchIntent == null) {
            pref.isVisible = false
            return
        }
        pref.setOnPreferenceClickListener {
            startActivity(launchIntent)
            true
        }
    }

    private fun readKernelVersion(): String =
        runCatching {
            File("/proc/version").readText().trim().split(" ").take(3).joinToString(" ")
        }.getOrDefault("Linux 6.1")

    companion object {
        private const val PROP_PERF_PROFILE = "persist.amethystos.perf_profile"
    }
}
