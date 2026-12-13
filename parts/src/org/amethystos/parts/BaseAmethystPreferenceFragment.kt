/*
 * SPDX-FileCopyrightText: 2026 AmethystOS
 * SPDX-License-Identifier: Apache-2.0
 */

package org.amethystos.parts

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.android.settingslib.widget.SettingsBasePreferenceFragment
import java.util.concurrent.Executors

/**
 * Shared Material 3 Expressive base fragment for all AmethystParts screens.
 * Handles edge-to-edge bottom gesture-bar padding, collapsing toolbar title
 * updates on back-stack transitions, and off-main-thread I/O execution.
 */
abstract class BaseAmethystPreferenceFragment : SettingsBasePreferenceFragment() {

    protected abstract val titleResId: Int

    override fun onResume() {
        super.onResume()
        activity?.title = getString(titleResId)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val rv = listView ?: return
        val baseBottom = rv.paddingBottom
        rv.clipToPadding = false
        ViewCompat.setOnApplyWindowInsetsListener(rv) { v, insets ->
            val nav = insets.getInsets(WindowInsetsCompat.Type.navigationBars())
            v.setPadding(v.paddingLeft, v.paddingTop, v.paddingRight, baseBottom + nav.bottom)
            insets
        }
        ViewCompat.requestApplyInsets(rv)
    }

    protected fun <T> runAsync(work: () -> T, onUi: (T) -> Unit) {
        ioExecutor.execute {
            val result = work()
            mainHandler.post {
                if (isAdded && view != null) {
                    onUi(result)
                }
            }
        }
    }

    companion object {
        private val ioExecutor = Executors.newSingleThreadExecutor()
        private val mainHandler = Handler(Looper.getMainLooper())
    }
}
