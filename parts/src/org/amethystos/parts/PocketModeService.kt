/*
 * SPDX-FileCopyrightText: 2026 AmethystOS
 * SPDX-License-Identifier: Apache-2.0
 */

package org.amethystos.parts

import android.app.KeyguardManager
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock

/**
 * Single-shot proximity check on screen wake to prevent accidental pocket
 * wakes/touches. Unregisters the sensor immediately after one reading (or
 * after 600 ms) so idle battery impact is zero.
 */
class PocketModeService : Service() {

    private var sensorManager: SensorManager? = null
    private var proximitySensor: Sensor? = null
    private val handler = Handler(Looper.getMainLooper())
    private var activeListener: SensorEventListener? = null

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == Intent.ACTION_SCREEN_ON && isEnabled(context)) {
                checkProximityOnce()
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        sensorManager = getSystemService(SensorManager::class.java)
        proximitySensor = sensorManager?.getDefaultSensor(Sensor.TYPE_PROXIMITY)
        registerReceiver(
            screenReceiver,
            IntentFilter(Intent.ACTION_SCREEN_ON),
            Context.RECEIVER_NOT_EXPORTED,
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onDestroy() {
        unregisterReceiver(screenReceiver)
        clearSensorListener()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun checkProximityOnce() {
        val sm = sensorManager ?: return
        val sensor = proximitySensor ?: return
        clearSensorListener()

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                clearSensorListener()
                val distance = event.values.firstOrNull() ?: return
                val km = getSystemService(KeyguardManager::class.java)
                if (distance < sensor.maximumRange && km?.isKeyguardLocked == true) {
                    getSystemService(PowerManager::class.java)
                        ?.goToSleep(SystemClock.uptimeMillis())
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        activeListener = listener
        // amethyst uses Xiaomi's virtual ultrasound proximity HAL (sensors.ultrasoundproximity.so):
        // SENSOR_DELAY_UI avoids DSP power spikes and 900 ms gives the ultrasound emitter time to settle.
        sm.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
        handler.postDelayed({ clearSensorListener() }, 900L)
    }

    private fun clearSensorListener() {
        handler.removeCallbacksAndMessages(null)
        activeListener?.let { sensorManager?.unregisterListener(it) }
        activeListener = null
    }

    companion object {
        private const val PREFS_NAME = "amethyst_pocket_mode"
        private const val KEY_ENABLED = "enabled"

        fun isEnabled(context: Context): Boolean =
            context.createDeviceProtectedStorageContext()
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getBoolean(KEY_ENABLED, false)

        fun setEnabled(context: Context, enabled: Boolean) {
            context.createDeviceProtectedStorageContext()
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_ENABLED, enabled)
                .apply()
        }
    }
}
