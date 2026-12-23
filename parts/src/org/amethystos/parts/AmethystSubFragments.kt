/*
 * SPDX-FileCopyrightText: 2026 AmethystOS
 * SPDX-License-Identifier: Apache-2.0
 */

package org.amethystos.parts

import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import android.os.PowerManager
import android.os.SystemProperties
import android.provider.Settings
import androidx.preference.ListPreference
import androidx.preference.Preference
import androidx.preference.SwitchPreferenceCompat
import java.io.File

class PerfSubFragment : BaseAmethystPreferenceFragment() {

    override val titleResId: Int = R.string.category_performance

    override fun onResume() {
        super.onResume()
        findPreference<ListPreference>("amethyst_perf_profile")?.value =
            PerformanceProfileManager.getCurrentProfile()
        refreshTelemetry()
    }

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        setPreferencesFromResource(R.xml.amethyst_sub_perf, rootKey)
        val ctx = requireContext()

        val perfPref = findPreference<ListPreference>("amethyst_perf_profile")
        perfPref?.value = PerformanceProfileManager.getCurrentProfile()
        perfPref?.setOnPreferenceChangeListener { _, newValue ->
            PerformanceProfileManager.applyProfile(ctx, newValue as String)
            refreshTelemetry()
            true
        }

        val gameModePref = findPreference<SwitchPreferenceCompat>("amethyst_perf_game_mode")
        gameModePref?.isChecked = GameModeHelper.isEnabled(ctx)
        gameModePref?.setOnPreferenceChangeListener { _, newValue ->
            val enabled = newValue as Boolean
            GameModeHelper.setEnabled(ctx, enabled)
            val svc = Intent(ctx, RefreshRateService::class.java)
            if (enabled || PerAppRefreshStore.isEnabled(ctx)) ctx.startService(svc) else ctx.stopService(svc)
            true
        }

        findPreference<Preference>("amethyst_perf_reset")?.setOnPreferenceClickListener {
            PerformanceProfileManager.applyProfile(ctx, PerformanceProfileManager.PROFILE_BALANCED)
            perfPref?.value = PerformanceProfileManager.PROFILE_BALANCED
            refreshTelemetry()
            true
        }

        refreshTelemetry()
    }

    private fun refreshTelemetry() {
        val ctx = context ?: return
        runAsync(
            work = { SystemTelemetry.readSummary(ctx) },
            onUi = { summary -> findPreference<Preference>("amethyst_perf_telemetry")?.summary = summary },
        )
    }
}

class DisplaySubFragment : BaseAmethystPreferenceFragment() {

    override val titleResId: Int = R.string.category_display

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        setPreferencesFromResource(R.xml.amethyst_sub_display, rootKey)
        val ctx = requireContext()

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
        val pickerPref = findPreference<Preference>("amethyst_display_per_app_rr_picker")
        perAppRrPref?.isChecked = PerAppRefreshStore.isEnabled(ctx)
        // The picker only makes sense while per-app rules are active.
        pickerPref?.isEnabled = PerAppRefreshStore.isEnabled(ctx)
        perAppRrPref?.setOnPreferenceChangeListener { _, newValue ->
            val enabled = newValue as Boolean
            PerAppRefreshStore.setEnabled(ctx, enabled)
            pickerPref?.isEnabled = enabled
            if (!enabled) {
                // Clear the last per-app bounds before the service is torn down;
                // otherwise a previous 120 Hz override survives the toggle.
                PerformanceProfileManager.applyProfile(ctx, PerformanceProfileManager.getCurrentProfile())
            }
            val svc = Intent(ctx, RefreshRateService::class.java)
            if (enabled || GameModeHelper.isEnabled(ctx)) ctx.startService(svc) else ctx.stopService(svc)
            true
        }

        findPreference<Preference>("amethyst_display_per_app_rr_picker")?.setOnPreferenceClickListener {
            startActivity(Intent(ctx, PerAppRefreshActivity::class.java))
            true
        }
    }
}

class AudioSubFragment : BaseAmethystPreferenceFragment() {

    override val titleResId: Int = R.string.category_audio

    override fun onResume() {
        super.onResume()
        val ctx = context ?: return
        runAsync(
            work = { AudioRoutingHelper.activeOutputSummary(ctx) },
            onUi = { summary -> findPreference<Preference>("amethyst_audio_active_output")?.summary = summary },
        )
    }

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        setPreferencesFromResource(R.xml.amethyst_sub_audio, rootKey)
        val safeRoutingPref = findPreference<SwitchPreferenceCompat>("amethyst_audio_safe_routing")
        val bothDspInstalled = hasLauncher(PKG_DOLBY) && hasLauncher(PKG_VIPER)
        bindAudioLauncher("amethyst_audio_dolby", PKG_DOLBY, bothDspInstalled, safeRoutingPref)
        bindAudioLauncher("amethyst_audio_viper", PKG_VIPER, bothDspInstalled, safeRoutingPref)
    }

    private fun hasLauncher(packageName: String): Boolean =
        requireContext().packageManager.getLaunchIntentForPackage(packageName) != null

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
                    .setPositiveButton(R.string.audio_guard_continue) { _, _ -> startActivity(launchIntent) }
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

    companion object {
        private const val PKG_DOLBY = "org.lunaris.dolby"
        private const val PKG_VIPER = "com.llsl.viper4android"
    }
}

class PrivacySubFragment : BaseAmethystPreferenceFragment() {

    override val titleResId: Int = R.string.category_privacy

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        setPreferencesFromResource(R.xml.amethyst_sub_privacy, rootKey)
        val ctx = requireContext()
        val cr = ctx.contentResolver

        val pocketPref = findPreference<SwitchPreferenceCompat>("amethyst_display_pocket_mode")
        pocketPref?.isChecked = PocketModeService.isEnabled(ctx)
        pocketPref?.setOnPreferenceChangeListener { _, newValue ->
            val enabled = newValue as Boolean
            PocketModeService.setEnabled(ctx, enabled)
            val svc = Intent(ctx, PocketModeService::class.java)
            if (enabled) ctx.startService(svc) else ctx.stopService(svc)
            true
        }

        val usbLockPref = findPreference<SwitchPreferenceCompat>("amethyst_privacy_usb_lock")
        usbLockPref?.isChecked = UsbLockService.isEnabled(ctx)
        usbLockPref?.setOnPreferenceChangeListener { _, newValue ->
            val enabled = newValue as Boolean
            UsbLockService.setEnabled(ctx, enabled)
            val svc = Intent(ctx, UsbLockService::class.java)
            if (enabled) ctx.startService(svc) else ctx.stopService(svc)
            true
        }

        val dnsPref = findPreference<ListPreference>("amethyst_privacy_dns")
        val currentPreset = PrivateDnsHelper.getCurrentPreset(cr)
        dnsPref?.value = currentPreset
        if (currentPreset == PrivateDnsHelper.PRESET_CUSTOM) {
            val host = PrivateDnsHelper.getCustomHost(cr)
            if (host.isNotBlank()) {
                dnsPref?.summary = getString(R.string.privacy_dns_custom_fmt, host)
            }
        }
        dnsPref?.setOnPreferenceChangeListener { _, newValue ->
            val preset = newValue as String
            if (preset == PrivateDnsHelper.PRESET_CUSTOM) {
                val host = PrivateDnsHelper.getCustomHost(cr)
                if (host.isBlank()) return@setOnPreferenceChangeListener false
                dnsPref.summary = getString(R.string.privacy_dns_custom_fmt, host)
                return@setOnPreferenceChangeListener true
            }
            PrivateDnsHelper.applyPreset(cr, preset)
            dnsPref.summary = "%s"
            true
        }

        val doubleTapCamPref = findPreference<SwitchPreferenceCompat>("amethyst_camera_double_tap_power")
        val doubleTapDisabled = Settings.Secure.getInt(cr, "camera_double_tap_power_gesture_disabled", 0) == 1
        doubleTapCamPref?.isChecked = !doubleTapDisabled
        doubleTapCamPref?.setOnPreferenceChangeListener { _, newValue ->
            val enabled = newValue as Boolean
            Settings.Secure.putInt(cr, "camera_double_tap_power_gesture_disabled", if (enabled) 0 else 1)
            true
        }
    }
}

class HardwareSubFragment : BaseAmethystPreferenceFragment() {

    override val titleResId: Int = R.string.category_hardware

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        setPreferencesFromResource(R.xml.amethyst_sub_hardware, rootKey)
        val ctx = requireContext()
        val version = SystemProperties.get("ro.amethystos.version", "0.6.4")
        val androidVersion = SystemProperties.get("ro.build.version.release", "17")
        findPreference<Preference>("amethyst_about_version")?.summary =
            "AmethystOS $version · Android $androidVersion"
        findPreference<Preference>("amethyst_about_build_date")?.summary =
            SystemProperties.get("ro.build.date", "Unknown")

        runAsync(
            work = {
                val cam = CameraInfoHelper.readSensorSummary(ctx)
                val hw = HardwareInfoHelper.readSummary(ctx)
                val kernel = runCatching {
                    File("/proc/version").readText().trim().split(" ").take(3).joinToString(" ")
                }.getOrDefault("Linux 6.1")
                val cycles = runCatching {
                    File("/sys/class/power_supply/battery/cycle_count").readText().trim().toIntOrNull()
                }.getOrNull()
                Triple(cam, hw, kernel) to cycles
            },
            onUi = { (triple, cycles) ->
                val (cam, hw, kernel) = triple
                findPreference<Preference>("amethyst_camera_sensors")?.summary = cam
                findPreference<Preference>("amethyst_about_hardware")?.summary = hw
                findPreference<Preference>("amethyst_about_kernel")?.summary = kernel
                findPreference<Preference>("amethyst_battery_health")?.summary =
                    cycles?.let { getString(R.string.battery_cycles_fmt, it) } ?: "n/a"
            },
        )

        findPreference<Preference>("amethyst_power_reboot_recovery")?.setOnPreferenceClickListener {
            confirmReboot(R.string.power_reboot_recovery_title, "recovery")
            true
        }
        findPreference<Preference>("amethyst_power_reboot_bootloader")?.setOnPreferenceClickListener {
            confirmReboot(R.string.power_reboot_bootloader_title, "bootloader")
            true
        }
    }

    private fun confirmReboot(titleResId: Int, mode: String) {
        val ctx = requireContext()
        AlertDialog.Builder(ctx)
            .setTitle(titleResId)
            .setMessage(R.string.power_reboot_confirm)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                runCatching { ctx.getSystemService(PowerManager::class.java)?.reboot(mode) }
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }
}

class DeskSubFragment : BaseAmethystPreferenceFragment() {

    override val titleResId: Int = R.string.category_desk

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        setPreferencesFromResource(R.xml.amethyst_sub_desk, rootKey)
        val ctx = requireContext()
        val cr = ctx.contentResolver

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

        findPreference<Preference>("amethyst_desk_touchpad")?.setOnPreferenceClickListener {
            startActivity(Intent(ctx, DeskTouchpadActivity::class.java))
            true
        }
    }
}
