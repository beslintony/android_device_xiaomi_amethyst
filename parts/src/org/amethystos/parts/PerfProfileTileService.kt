/*
 * SPDX-FileCopyrightText: 2026 AmethystOS
 * SPDX-License-Identifier: Apache-2.0
 */

package org.amethystos.parts

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

class PerfProfileTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        updateTile(PerformanceProfileManager.getCurrentProfile())
    }

    override fun onClick() {
        super.onClick()
        val next = PerformanceProfileManager.nextProfile(PerformanceProfileManager.getCurrentProfile())
        PerformanceProfileManager.applyProfile(this, next)
        updateTile(next)
    }

    private fun updateTile(profile: String) {
        val tile = qsTile ?: return
        tile.label = getString(R.string.perf_profile_title)
        tile.subtitle = getString(PerformanceProfileManager.labelResFor(profile))
        tile.state = when (profile) {
            PerformanceProfileManager.PROFILE_BALANCED -> Tile.STATE_INACTIVE
            else -> Tile.STATE_ACTIVE
        }
        tile.updateTile()
    }
}
