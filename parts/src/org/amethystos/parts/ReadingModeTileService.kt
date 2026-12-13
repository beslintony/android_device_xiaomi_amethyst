/*
 * SPDX-FileCopyrightText: 2026 AmethystOS
 * SPDX-License-Identifier: Apache-2.0
 */

package org.amethystos.parts

import android.provider.Settings
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

/**
 * One-tap OLED Reading Mode Quick Settings tile: toggles Android's native
 * hardware-accelerated grayscale (monochromacy) display transform.
 */
class ReadingModeTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        updateTile(isGrayscaleEnabled())
    }

    override fun onClick() {
        super.onClick()
        val next = !isGrayscaleEnabled()
        val cr = contentResolver
        if (next) {
            Settings.Secure.putInt(cr, KEY_DALTONIZER, MODE_MONOCHROMACY)
            Settings.Secure.putInt(cr, KEY_DALTONIZER_ENABLED, 1)
        } else {
            Settings.Secure.putInt(cr, KEY_DALTONIZER_ENABLED, 0)
        }
        updateTile(next)
    }

    private fun isGrayscaleEnabled(): Boolean {
        val cr = contentResolver
        return Settings.Secure.getInt(cr, KEY_DALTONIZER_ENABLED, 0) == 1 &&
            Settings.Secure.getInt(cr, KEY_DALTONIZER, -1) == MODE_MONOCHROMACY
    }

    private fun updateTile(active: Boolean) {
        val tile = qsTile ?: return
        tile.label = getString(R.string.reading_tile_label)
        tile.subtitle = getString(if (active) R.string.reading_tile_on else R.string.reading_tile_off)
        tile.state = if (active) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.updateTile()
    }

    companion object {
        private const val KEY_DALTONIZER_ENABLED = "accessibility_display_daltonizer_enabled"
        private const val KEY_DALTONIZER = "accessibility_display_daltonizer"
        private const val MODE_MONOCHROMACY = 0
    }
}
