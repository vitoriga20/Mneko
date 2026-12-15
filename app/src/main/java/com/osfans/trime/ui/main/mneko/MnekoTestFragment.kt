/*
 * SPDX-FileCopyrightText: 2025 Mneko contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.osfans.trime.ui.main.mneko

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import com.osfans.trime.R
import com.osfans.trime.data.prefs.AppPrefs
import com.osfans.trime.ui.main.MainActivity

class MnekoTestFragment : Fragment() {
    private val prefs = AppPrefs.defaultInstance()
    private lateinit var page: MnekoPage

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        page = MnekoPage(requireContext())
        build()
        return page.root
    }

    private fun build() {
        page.reset()
        page.detailHeader(
            getString(R.string.mneko_ui_kicker_test),
            getString(R.string.mneko_ui_action_test),
            getString(R.string.mneko_ui_desc_test),
        ) { findNavController().navigateUp() }

        page.card {
            addView(page.text(getString(R.string.mneko_ui_test_note), R.dimen.mneko_text_small, R.color.mneko_muted))
        }
        page.primaryButton(getString(R.string.mneko_ui_test_open)) {
            (activity as? MainActivity)?.showTestInputPanel()
        }

        page.section(getString(R.string.mneko_ui_test_strategy))
        page.statusPanel(
            getString(R.string.mneko_ui_switch_engine) to
                getString(if (prefs.mneko.enabled.getValue()) R.string.mneko_ui_engine_on_code else R.string.mneko_ui_engine_off_code),
            getString(R.string.mneko_ui_status_confidence) to "${prefs.mneko.kaomojiMinConfidence.getValue()}%",
            getString(R.string.mneko_ui_status_ratio) to
                "${prefs.mneko.curatedWeight.getValue()}% / ${prefs.mneko.mineWeight.getValue()}%",
        )
    }
}
