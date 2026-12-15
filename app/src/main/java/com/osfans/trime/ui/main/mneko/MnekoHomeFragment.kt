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
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.view.setPadding
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import com.osfans.trime.BuildConfig
import com.osfans.trime.R
import com.osfans.trime.daemon.launchOnReady
import com.osfans.trime.data.prefs.AppPrefs
import com.osfans.trime.data.userdict.UserDictManager
import com.osfans.trime.ui.main.MainViewModel
import com.osfans.trime.ui.main.NavigationRoute
import com.osfans.trime.ui.setup.SetupActivity
import com.osfans.trime.util.navigateWithAnim
import com.osfans.trime.util.startActivity
import kotlinx.coroutines.launch

class MnekoHomeFragment : Fragment() {
    private val viewModel: MainViewModel by activityViewModels()
    private val prefs = AppPrefs.defaultInstance()
    private lateinit var page: MnekoPage
    private var schemeTitle: TextView? = null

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
        page.brandHeader(getString(R.string.mneko_ui_local_badge))
        page.space(R.dimen.mneko_space_6)
        page.eyebrow(getString(R.string.mneko_ui_home_kicker))
        page.heroTitle(getString(R.string.mneko_ui_home_title))
        page.description(getString(R.string.mneko_ui_home_desc))
        page.divider()

        page.section(getString(R.string.mneko_ui_section_scheme), getString(R.string.mneko_ui_scheme_code))
        val schemeCard = page.card(accent = true) {
            addView(
                page.text(
                    getString(R.string.mneko_ui_scheme_code),
                    R.dimen.mneko_text_micro,
                    R.color.mneko_muted,
                    mono = true,
                    letterSpacing = 0.12f,
                ),
            )
            val title = page.text(
                getString(R.string.mneko_ui_no_scheme),
                R.dimen.mneko_text_body,
                R.color.mneko_ink,
                bold = true,
            ).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                ).apply { topMargin = context.mnekoPx(R.dimen.mneko_space_2) }
            }
            schemeTitle = title
            addView(title)
            addView(
                page.text(
                    "RIME / LOCAL",
                    R.dimen.mneko_text_micro,
                    R.color.mneko_muted,
                    mono = true,
                ).apply {
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                    ).apply { topMargin = context.mnekoPx(R.dimen.mneko_space_3) }
                },
            )
        }
        schemeCard.isClickable = true
        schemeCard.isFocusable = true
        schemeCard.setOnClickListener { navigate(NavigationRoute.Scheme) }
        loadSchemeName()

        val dictAction =
            page.quickAction(
                R.drawable.ic_baseline_book_24,
                getString(R.string.mneko_ui_action_dict),
                getString(R.string.mneko_ui_action_dict_desc, 0),
            ) { navigate(NavigationRoute.Dictionary) }
        page.quickActionGrid(
            page.quickAction(R.drawable.mneko_ic_download, getString(R.string.mneko_ui_action_deploy), getString(R.string.mneko_ui_action_deploy_desc)) { deploy() },
            page.quickAction(R.drawable.ic_baseline_edit_24, getString(R.string.mneko_ui_action_test), getString(R.string.mneko_ui_action_test_desc)) { navigate(NavigationRoute.Test) },
            dictAction,
        )
        loadDictCount(dictAction)

        page.section(getString(R.string.mneko_ui_section_engine), getString(R.string.mneko_ui_engine_code))
        page.card {
            val heading = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            heading.addView(
                ImageView(context).apply {
                    setImageResource(R.drawable.mneko_ic_spark)
                    setColorFilter(context.mnekoColor(R.color.mneko_accent))
                },
                LinearLayout.LayoutParams(context.mnekoPx(R.dimen.mneko_space_5), context.mnekoPx(R.dimen.mneko_space_5)),
            )
            val copy = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
            copy.addView(page.text(getString(R.string.mneko_ui_engine_title), R.dimen.mneko_text_row, R.color.mneko_ink, bold = true))
            copy.addView(
                page.text(
                    getString(if (prefs.mneko.enabled.getValue()) R.string.mneko_ui_engine_on else R.string.mneko_ui_engine_off),
                    R.dimen.mneko_text_small,
                    R.color.mneko_muted,
                ).apply {
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                    ).apply { topMargin = context.mnekoPx(R.dimen.mneko_space_1) / 2 }
                },
            )
            heading.addView(copy, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = context.mnekoPx(R.dimen.mneko_space_2)
            })
            val switch = MnekoSwitchView(context).apply {
                isChecked = prefs.mneko.enabled.getValue()
                setOnCheckedChangeListener { checked ->
                    prefs.mneko.enabled.setValue(checked)
                    view?.post { build() }
                }
            }
            heading.addView(
                switch,
                LinearLayout.LayoutParams(context.mnekoPx(R.dimen.mneko_switch_width), context.mnekoPx(R.dimen.mneko_switch_height)),
            )
            addView(heading)

            page.previewPanelIn(
                target = this,
                label = "${getString(R.string.mneko_ui_append_preview)} / PRIVATE",
                body = MnekoSamples.happyPreview(
                    requireContext(),
                    getString(R.string.mneko_ui_sample_sentence),
                ),
                meta = "${getString(R.string.mneko_ui_preview_meta)} · ${getString(R.string.mneko_ui_preview_local)}",
            )

            val footer = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, context.mnekoPx(R.dimen.mneko_space_3), 0, 0)
            }
            footer.addView(
                page.text(getString(R.string.mneko_ui_engine_footer), R.dimen.mneko_text_caption, R.color.mneko_muted),
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
            )
            footer.addView(
                page.text(getString(R.string.mneko_ui_engine_adjust), R.dimen.mneko_text_caption, R.color.mneko_accent).apply {
                    isClickable = true
                    setOnClickListener { navigate(NavigationRoute.Mneko) }
                },
            )
            addView(footer)
        }

        entryGroup(R.string.mneko_ui_group_input, MnekoEntries.input)
        entryGroup(R.string.mneko_ui_group_prefs, MnekoEntries.preferences)
        entryGroup(R.string.mneko_ui_group_more, MnekoEntries.more)

        page.footnote(
            getString(R.string.mneko_ui_foot_left),
            getString(R.string.mneko_ui_version, BuildConfig.VERSION_NAME),
        )
    }

    private fun entryGroup(titleRes: Int, entries: List<MnekoEntries.Entry>) {
        page.section(getString(titleRes))
        entries.forEach { entry ->
            page.entryRow(
                entry.icon,
                getString(entry.title),
                getString(entry.description),
            ) {
                if (entry.wizard) {
                    openSetupWizard()
                } else {
                    navigate(entry.route())
                }
            }
        }
    }

    private fun openSetupWizard() {
        AppPrefs.defaultInstance().internal.skipSetup.setValue(false)
        startActivity<SetupActivity>()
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

    /** 用户词库数量来自 librime，必须等引擎就绪后再取，避免在 UI 线程触碰原生层。 */
    private fun loadDictCount(action: View) {
        val label = ((action as? LinearLayout)?.getChildAt(2) as? TextView) ?: return
        viewLifecycleOwner.lifecycleScope.launch {
            val count =
                runCatching {
                    viewModel.rime.runOnReady { UserDictManager.getUserDictList().size }
                }.getOrDefault(0)
            label.text = getString(R.string.mneko_ui_action_dict_desc, count)
        }
    }

    private fun deploy() {
        Toast.makeText(requireContext(), R.string.mneko_ui_deploy_started, Toast.LENGTH_SHORT).show()
        viewModel.rime.launchOnReady { it.deploy() }
    }

    private fun navigate(route: NavigationRoute) {
        findNavController().navigateWithAnim(route)
    }
}
