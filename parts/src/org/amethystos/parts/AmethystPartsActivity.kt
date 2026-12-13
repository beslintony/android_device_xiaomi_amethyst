/*
 * SPDX-FileCopyrightText: 2026 AmethystOS
 * SPDX-License-Identifier: Apache-2.0
 */

package org.amethystos.parts

import android.os.Bundle
import androidx.fragment.app.Fragment
import com.android.settingslib.collapsingtoolbar.CollapsingToolbarBaseActivity

/**
 * Single dispatcher activity for AmethystOS Settings -> System sub-menus.
 * Each unpacked System menu entry is declared as an <activity-alias> in
 * AndroidManifest.xml targeting this activity.
 */
class AmethystPartsActivity : CollapsingToolbarBaseActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) {
            val fragment = resolveFragment(intent?.component?.className)
            supportFragmentManager
                .beginTransaction()
                .replace(
                    com.android.settingslib.collapsingtoolbar.R.id.content_frame,
                    fragment,
                )
                .commit()
        }
    }

    private fun resolveFragment(aliasClassName: String?): Fragment =
        when (aliasClassName?.substringAfterLast('.')) {
            "PerfSettings" -> PerfSubFragment()
            "DisplaySettings" -> DisplaySubFragment()
            "AudioSettings" -> AudioSubFragment()
            "PrivacySettings" -> PrivacySubFragment()
            "DeskSettings" -> DeskSubFragment()
            "HardwareSettings" -> HardwareSubFragment()
            else -> PerfSubFragment()
        }
}
