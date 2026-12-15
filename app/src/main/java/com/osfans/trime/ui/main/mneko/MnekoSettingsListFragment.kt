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
import com.osfans.trime.BuildConfig
import com.osfans.trime.R
import com.osfans.trime.data.prefs.AppPrefs
import com.osfans.trime.ui.setup.SetupActivity
import com.osfans.trime.util.navigateWithAnim
import com.osfans.trime.util.startActivity

class MnekoSettingsListFragment : Fragment() {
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
        page.primaryHeader(
            getString(R.string.mneko_ui_tab_settings),
            getString(R.string.mneko_ui_settings_desc),
            getString(R.string.mneko_ui_settings_kicker),
        )
        group(R.string.mneko_ui_group_input, MnekoEntries.input)
        group(R.string.mneko_ui_group_prefs, MnekoEntries.preferences)
        group(R.string.mneko_ui_group_more, MnekoEntries.more)
        page.footnote(
            getString(R.string.mneko_ui_foot_left),
            getString(R.string.mneko_ui_version, BuildConfig.VERSION_NAME),
        )
    }

    private fun group(titleRes: Int, entries: List<MnekoEntries.Entry>) {
        page.section(getString(titleRes))
        entries.forEach { entry ->
            page.entryRow(entry.icon, getString(entry.title), getString(entry.description)) {
                if (entry.wizard) {
                    AppPrefs.defaultInstance().internal.skipSetup.setValue(false)
                    startActivity<SetupActivity>()
                } else {
                    findNavController().navigateWithAnim(entry.route())
                }
            }
        }
    }
}
