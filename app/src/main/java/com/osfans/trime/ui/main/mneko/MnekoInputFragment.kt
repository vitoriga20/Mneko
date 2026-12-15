/*
 * SPDX-FileCopyrightText: 2025 Mneko contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.osfans.trime.ui.main.mneko

import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import com.osfans.trime.R
import com.osfans.trime.data.prefs.AppPrefs
import com.osfans.trime.ui.main.MainViewModel
import com.osfans.trime.ui.main.NavigationRoute
import com.osfans.trime.util.navigateWithAnim
import kotlinx.coroutines.launch

class MnekoInputFragment : Fragment() {
    private val viewModel: MainViewModel by activityViewModels()
    private val prefs = AppPrefs.defaultInstance()
    private lateinit var page: MnekoPage
    private var schemeTitle: TextView? = null
    private var deploying = false
    private var lastDeploy: String? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        page = MnekoPage(requireContext())
        build()
        return page.root
    }

    override fun onResume() {
        super.onResume()
        if (::page.isInitialized) build()
    }

    private fun build() {
        page.reset()
        page.primaryHeader(
            getString(R.string.mneko_ui_input_title),
            getString(R.string.mneko_ui_input_desc),
            getString(R.string.mneko_ui_input_kicker),
        )

        page.section(getString(R.string.mneko_ui_section_scheme), getString(R.string.mneko_ui_scheme_code))
        val card = page.card(accent = true) {
            val title = page.text(getString(R.string.mneko_ui_no_scheme), R.dimen.mneko_text_body, R.color.mneko_ink, bold = true)
            schemeTitle = title
            addView(title)
        }
        card.isClickable = true
        card.setOnClickListener { navigate(NavigationRoute.Scheme) }
        loadSchemeName()

        page.space(R.dimen.mneko_space_2)
        page.quickActionGrid(
            page.quickAction(
                R.drawable.mneko_ic_download,
                getString(if (deploying) R.string.mneko_ui_deploying_title else R.string.mneko_ui_redeploy),
                getString(R.string.mneko_ui_action_deploy_desc),
            ) { startDeploy() },
            page.quickAction(
                R.drawable.ic_baseline_edit_24,
                getString(R.string.mneko_ui_action_test),
                getString(R.string.mneko_ui_action_test_desc_short),
            ) { navigate(NavigationRoute.Test) },
        )

        entryGroup(R.string.mneko_ui_group_input_manage, MnekoEntries.input)
        entryGroup(
            R.string.mneko_ui_group_prefs,
            listOf(
                MnekoEntries.preferences[1],
                MnekoEntries.preferences[2],
                MnekoEntries.preferences[3],
            ),
        )

        page.section(getString(R.string.mneko_ui_section_deploy_status), getString(R.string.mneko_ui_deploy_code))
        page.statusPanel(
            getString(if (deploying) R.string.mneko_ui_deploying_title else R.string.mneko_ui_section_deploy_status) to
                (if (deploying) "…" else "READY"),
            getString(R.string.mneko_ui_deploy_last) to (lastDeploy ?: "—"),
        )
    }

    private fun entryGroup(titleRes: Int, entries: List<MnekoEntries.Entry>) {
        page.section(getString(titleRes))
        entries.forEach { entry ->
            page.entryRow(entry.icon, getString(entry.title), getString(entry.description)) {
                navigate(entry.route())
            }
        }
    }

    private fun loadSchemeName() {
        viewLifecycleOwner.lifecycleScope.launch {
            val name =
                runCatching {
                    viewModel.rime.runOnReady { enabledSchemes().firstOrNull()?.name.orEmpty() }
                }.getOrDefault("")
            schemeTitle?.text = name.ifBlank { getString(R.string.mneko_ui_no_scheme) }
        }
    }

    private fun startDeploy() {
        if (deploying) return
        deploying = true
        build()
        viewLifecycleOwner.lifecycleScope.launch {
            val success = runCatching { viewModel.rime.runOnReady { deploy() } }.isSuccess
            deploying = false
            lastDeploy = getString(if (success) R.string.mneko_ui_deploy_done else R.string.mneko_ui_deploy_failed)
            if (isAdded) build()
        }
    }

    private fun navigate(route: NavigationRoute) {
        findNavController().navigateWithAnim(route)
    }
}
