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
import androidx.navigation.fragment.findNavController
import com.osfans.trime.R
import com.osfans.trime.data.prefs.AppPrefs
import com.osfans.trime.ui.main.NavigationRoute
import com.osfans.trime.util.navigateWithAnim

class MnekoLabFragment : Fragment() {
    private val prefs = AppPrefs.defaultInstance()
    private lateinit var page: MnekoPage
    private var testText: String = ""
    private var mood: String = "happy"
    private var previewBody: TextView? = null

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
            getString(R.string.mneko_ui_tab_mneko),
            getString(R.string.mneko_ui_mneko_desc),
            getString(R.string.mneko_ui_mneko_kicker),
        )
        page.space(R.dimen.mneko_space_2)
        page.toggleRow(
            getString(R.string.mneko_ui_switch_engine),
            getString(if (prefs.mneko.enabled.getValue()) R.string.mneko_ui_engine_on else R.string.mneko_ui_engine_off),
            prefs.mneko.enabled.getValue(),
        ) { checked ->
            prefs.mneko.enabled.setValue(checked)
            view?.post { build() }
        }

        page.section(
            getString(R.string.mneko_ui_preview_section),
            getString(if (prefs.mneko.enabled.getValue()) R.string.mneko_ui_engine_on_code else R.string.mneko_ui_engine_off_code),
        )
        page.card {
            addView(page.text(getString(R.string.mneko_ui_input_text_label), R.dimen.mneko_text_caption, R.color.mneko_muted))
            addView(
                page.inputField(
                    hint = getString(R.string.mneko_ui_input_text_hint),
                    value = testText,
                    multiline = true,
                ) { text ->
                    testText = text
                    updatePreview()
                },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = context.mnekoPx(R.dimen.mneko_space_2)
                },
            )
            val panel = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundResource(R.drawable.mneko_bg_preview)
                setPadding(
                    context.mnekoPx(R.dimen.mneko_space_4),
                    context.mnekoPx(R.dimen.mneko_space_4),
                    context.mnekoPx(R.dimen.mneko_space_4),
                    context.mnekoPx(R.dimen.mneko_space_4),
                )
            }
            panel.addView(
                page.text(
                    "${getString(R.string.mneko_ui_append_preview)} / LOCAL",
                    R.dimen.mneko_text_micro,
                    R.color.mneko_muted,
                    mono = true,
                    letterSpacing = 0.12f,
                ),
            )
            val body = page.text(
                MnekoSamples.sample(
                    requireContext(),
                    testText.ifBlank { getString(R.string.mneko_ui_sample_sentence) },
                    mood,
                ),
                R.dimen.mneko_text_body,
                R.color.mneko_ink,
            ).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                ).apply { topMargin = context.mnekoPx(R.dimen.mneko_space_3) }
            }
            previewBody = body
            panel.addView(body)
            addView(
                panel,
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = context.mnekoPx(R.dimen.mneko_space_4)
                },
            )
        }

        page.section(getString(R.string.mneko_ui_choose_mood), mood.uppercase())
        page.card {
            val moods = MnekoSamples.moods(requireContext()).ifEmpty { listOf("happy") }
            page.selectRow(
                title = getString(R.string.mneko_ui_choose_mood),
                desc = getString(R.string.mneko_ui_mood_code),
                options = moods.map { it to it.replaceFirstChar { ch -> ch.uppercase() } },
                selected = mood,
                target = this,
            ) { selected ->
                mood = selected
                updatePreview()
            }
        }

        page.space(R.dimen.mneko_space_3)
        page.buttonRow(
            getString(R.string.mneko_ui_full_test),
            onPrimary = { navigate(NavigationRoute.Test) },
            secondaryTitle = getString(R.string.mneko_ui_engine_settings),
            onSecondary = { navigate(NavigationRoute.Mneko) },
        )

        page.section(getString(R.string.mneko_ui_status_confidence))
        page.statusPanel(
            getString(R.string.mneko_ui_status_confidence) to "${prefs.mneko.kaomojiMinConfidence.getValue()}%",
            getString(R.string.mneko_ui_status_ratio) to "${prefs.mneko.curatedWeight.getValue()}% / ${prefs.mneko.mineWeight.getValue()}%",
            getString(R.string.mneko_ui_status_moods) to "${MnekoSamples.moods(requireContext()).size}",
        )
    }

    private fun updatePreview() {
        previewBody?.text = MnekoSamples.sample(
            requireContext(),
            testText.ifBlank { getString(R.string.mneko_ui_sample_sentence) },
            mood,
        )
    }

    private fun navigate(route: NavigationRoute) {
        findNavController().navigateWithAnim(route)
    }
}
