/*
 * SPDX-FileCopyrightText: 2026 AmethystOS
 * SPDX-License-Identifier: Apache-2.0
 */

package org.amethystos.parts

import android.app.AlertDialog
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

    override fun onResume() {
        super.onResume()
        val ctx = context ?: return
        findPreference<ListPreference>("amethyst_perf_profile")?.value =
            PerformanceProfileManager.getCurrentProfile()
        findPreference<Preference>("amethyst_perf_telemetry")?.summary =
            SystemTelemetry.readSummary(ctx)
        findPreference<Preference>("amethyst_audio_active_output")?.summary =
            AudioRoutingHelper.activeOutputSummary(ctx)
    }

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

        val telemetryPref = findPreference<Preference>("amethyst_perf_telemetry")
        telemetryPref?.summary = SystemTelemetry.readSummary(requireContext())

        findPreference<Preference>("amethyst_perf_reset")?.setOnPreferenceClickListener {
            PerformanceProfileManager.applyProfile(requireContext(), PerformanceProfileManager.PROFILE_BALANCED)
            perfPref?.value = PerformanceProfileManager.PROFILE_BALANCED
            telemetryPref?.summary = SystemTelemetry.readSummary(requireContext())
            true
        }

        bindAction("amethyst_charging_control", Intent("org.lineageos.lineageparts.CHARGING_CONTROL_SETTINGS"))

        findPreference<Preference>("amethyst_audio_active_output")?.summary =
            AudioRoutingHelper.activeOutputSummary(requireContext())

        val safeRoutingPref = findPreference<SwitchPreferenceCompat>("amethyst_audio_safe_routing")
        val bothDspInstalled =
            hasLauncher(PKG_DOLBY) && hasLauncher(PKG_VIPER)
        bindAudioLauncher("amethyst_audio_dolby", PKG_DOLBY, bothDspInstalled, safeRoutingPref)
        bindAudioLauncher("amethyst_audio_viper", PKG_VIPER, bothDspInstalled, safeRoutingPref)

        val cr = requireContext().contentResolver

        bindAction("amethyst_display_colors", Intent(Settings.ACTION_DISPLAY_SETTINGS))

        val dcPref = findPreference<SwitchPreferenceCompat>("amethyst_display_dc_dimming")
        dcPref?.isChecked = SystemProperties.getBoolean("persist.amethystos.dc_dimming", false)
        dcPref?.setOnPreferenceChangeListener { _, newValue ->
            val enabled = newValue as Boolean
            runCatching {
                SystemProperties.set("persist.amethystos.dc_dimming", if (enabled) "true" else "false")
            }
            true
        }

        val perAppRrPref = findPreference<SwitchPreferenceCompat>("amethyst_display_per_app_rr")
        perAppRrPref?.isChecked = PerAppRefreshStore.isEnabled(requireContext())
        perAppRrPref?.setOnPreferenceChangeListener { _, newValue ->
            val enabled = newValue as Boolean
            PerAppRefreshStore.setEnabled(requireContext(), enabled)
            val svc = Intent(requireContext(), RefreshRateService::class.java)
            if (enabled) requireContext().startService(svc) else requireContext().stopService(svc)
            true
        }

        findPreference<Preference>("amethyst_display_per_app_rr_picker")?.setOnPreferenceClickListener {
            startActivity(Intent(requireContext(), PerAppRefreshActivity::class.java))
            true
        }

        val pocketPref = findPreference<SwitchPreferenceCompat>("amethyst_display_pocket_mode")
        pocketPref?.isChecked = PocketModeService.isEnabled(requireContext())
        pocketPref?.setOnPreferenceChangeListener { _, newValue ->
            val enabled = newValue as Boolean
            PocketModeService.setEnabled(requireContext(), enabled)
            val svc = Intent(requireContext(), PocketModeService::class.java)
            if (enabled) requireContext().startService(svc) else requireContext().stopService(svc)
            true
        }

        val usbLockPref = findPreference<SwitchPreferenceCompat>("amethyst_privacy_usb_lock")
        usbLockPref?.isChecked = UsbLockService.isEnabled(requireContext())
        usbLockPref?.setOnPreferenceChangeListener { _, newValue ->
            val enabled = newValue as Boolean
            UsbLockService.setEnabled(requireContext(), enabled)
            val svc = Intent(requireContext(), UsbLockService::class.java)
            if (enabled) requireContext().startService(svc) else requireContext().stopService(svc)
            true
        }

        val dnsPref = findPreference<ListPreference>("amethyst_privacy_dns")
        dnsPref?.value = PrivateDnsHelper.getCurrentPreset(cr)
        dnsPref?.setOnPreferenceChangeListener { _, newValue ->
            PrivateDnsHelper.applyPreset(cr, newValue as String)
            true
        }

        findPreference<Preference>("amethyst_camera_sensors")?.summary =
            CameraInfoHelper.readSensorSummary(requireContext())

        val doubleTapCamPref = findPreference<SwitchPreferenceCompat>("amethyst_camera_double_tap_power")
        val doubleTapDisabled = Settings.Secure.getInt(cr, "camera_double_tap_power_gesture_disabled", 0) == 1
        doubleTapCamPref?.isChecked = !doubleTapDisabled
        doubleTapCamPref?.setOnPreferenceChangeListener { _, newValue ->
            val enabled = newValue as Boolean
            Settings.Secure.putInt(cr, "camera_double_tap_power_gesture_disabled", if (enabled) 0 else 1)
            true
        }
        bindPackageLauncher("amethyst_camera_open_aperture", PKG_APERTURE)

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
        findPreference<Preference>("amethyst_desk_touchpad")?.setOnPreferenceClickListener {
            startActivity(Intent(requireContext(), DeskTouchpadActivity::class.java))
            true
        }

        val version = SystemProperties.get("ro.amethystos.version", "0.1.0")
        val channel = SystemProperties.get("ro.amethystos.channel", "UNOFFICIAL")
        findPreference<Preference>("amethyst_about_version")?.summary = "$version ($channel)"
        findPreference<Preference>("amethyst_about_build")?.summary =
            SystemProperties.get("ro.lineage.display.version", "LineageOS 24.0")
        findPreference<Preference>("amethyst_about_build_date")?.summary =
            SystemProperties.get("ro.build.date", "Unknown")
        findPreference<Preference>("amethyst_about_kernel")?.summary = readKernelVersion()
        findPreference<Preference>("amethyst_about_hardware")?.summary =
            HardwareInfoHelper.readSummary(requireContext())
        bindPackageLauncher("amethyst_about_backup", "com.stevesoltys.seedvault")
        bindPackageLauncher("amethyst_about_updater", "org.lineageos.updater")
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

    private fun hasLauncher(packageName: String): Boolean =
        requireContext().packageManager.getLaunchIntentForPackage(packageName) != null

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

    private fun bindAudioLauncher(
        key: String,
        packageName: String,
        bothDspInstalled: Boolean,
        safeRoutingPref: SwitchPreferenceCompat?,
    ) {
        val pref = findPreference<Preference>(key) ?: return
        val launchIntent = requireContext().packageManager.getLaunchIntentForPackage(packageName)
        if (launchIntent == null) {
            pref.isVisible = false
            return
        }
        pref.setOnPreferenceClickListener {
            if (bothDspInstalled && safeRoutingPref?.isChecked == true) {
                AlertDialog.Builder(requireContext())
                    .setTitle(R.string.audio_guard_dialog_title)
                    .setMessage(R.string.audio_guard_dialog_message)
                    .setPositiveButton(R.string.audio_guard_continue) { _, _ ->
                        startActivity(launchIntent)
                    }
                    .setNeutralButton(R.string.audio_guard_disable_warning) { _, _ ->
                        safeRoutingPref.isChecked = false
                        startActivity(launchIntent)
                    }
                    .setNegativeButton(android.R.string.cancel, null)
                    .show()
            } else {
                startActivity(launchIntent)
            }
            true
        }
    }

    private fun readKernelVersion(): String =
        runCatching {
            File("/proc/version").readText().trim().split(" ").take(3).joinToString(" ")
        }.getOrDefault("Linux 6.1")

    companion object {
        private const val PKG_DOLBY = "com.dolby.daxappui"
        private const val PKG_VIPER = "com.pittvandewitt.viperfx"
        private const val PKG_APERTURE = "org.lineageos.aperture"
    }
}
