/*
 * SPDX-FileCopyrightText: 2025 Mneko contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.osfans.trime.ui.main.mneko

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import com.osfans.trime.R
import com.osfans.trime.core.SchemaItem
import com.osfans.trime.core.data.UserDataManager
import com.osfans.trime.ui.main.MainViewModel
import com.osfans.trime.ui.main.NavigationRoute
import com.osfans.trime.util.navigateWithAnim
import com.osfans.trime.util.toast
import kotlinx.coroutines.launch

class MnekoSchemeFragment : Fragment() {
    private val viewModel: MainViewModel by activityViewModels()
    private lateinit var page: MnekoPage
    private var schemas: List<SchemaItem> = emptyList()
    private var selected: String? = null
    private var loading = true
    private var deploying = false

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        page = MnekoPage(requireContext())
        build()
        load()
        return page.root
    }

    private fun load() {
        viewLifecycleOwner.lifecycleScope.launch {
            val available =
                runCatching { viewModel.rime.runOnReady { availableSchemata().toList() } }
                    .getOrDefault(emptyList())
            val enabled =
                runCatching { viewModel.rime.runOnReady { enabledSchemes().map { it.id } } }
                    .getOrDefault(emptyList())
            schemas = available
            selected = enabled.firstOrNull() ?: available.firstOrNull()?.id
            loading = false
            build()
        }
    }

    private fun build() {
        page.reset()
        page.detailHeader(
            getString(R.string.mneko_ui_kicker_schemes),
            getString(R.string.mneko_ui_entry_scheme),
            getString(R.string.mneko_ui_desc_schemes),
        ) { findNavController().navigateUp() }

        if (loading) {
            page.card { addView(page.text("…", R.dimen.mneko_text_body, R.color.mneko_muted)) }
            return
        }
        if (schemas.isEmpty()) {
            page.card { addView(page.text(getString(R.string.mneko_ui_no_scheme), R.dimen.mneko_text_body, R.color.mneko_muted)) }
            return
        }
        page.card {
            schemas.forEachIndexed { index, schema ->
                if (index > 0) addView(page.hairline())
                val active = schema.id == selected
                val row = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = android.view.Gravity.CENTER_VERTICAL
                    minimumHeight = context.mnekoPx(R.dimen.mneko_touch_min)
                    setPadding(0, context.mnekoPx(R.dimen.mneko_space_3), 0, context.mnekoPx(R.dimen.mneko_space_3))
                    isClickable = true
                    setOnClickListener {
                        selected = schema.id
                        build()
                    }
                }
                row.addView(
                    page.text(if (active) "●" else "○", R.dimen.mneko_text_row, if (active) R.color.mneko_accent else R.color.mneko_muted),
                    LinearLayout.LayoutParams(context.mnekoPx(R.dimen.mneko_space_5), LinearLayout.LayoutParams.WRAP_CONTENT),
                )
                val copy = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
                copy.addView(page.text(schema.name, R.dimen.mneko_text_row, R.color.mneko_ink, bold = active))
                copy.addView(
                    page.text(schema.id, R.dimen.mneko_text_micro, R.color.mneko_muted, mono = true).apply {
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.WRAP_CONTENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT,
                        ).apply { topMargin = context.mnekoPx(R.dimen.mneko_space_1) / 2 }
                    },
                )
                row.addView(copy, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                addView(row)
            }
        }

        page.primaryButton(
            getString(if (deploying) R.string.mneko_ui_deploying_title else R.string.mneko_ui_deploy_selected),
        ) { deploySelected() }
        page.secondaryButton(getString(R.string.mneko_ui_go_test)) {
            findNavController().navigateWithAnim(NavigationRoute.Test)
        }
    }

    private fun deploySelected() {
        val id = selected ?: return
        if (deploying) return
        deploying = true
        build()
        viewLifecycleOwner.lifecycleScope.launch {
            val success =
                runCatching {
                    viewModel.rime.runOnReady {
                        setEnabledSchemata(arrayOf(id))
                        deploy()
                        UserDataManager.sync()
                    }
                }.isSuccess
            deploying = false
            if (!isAdded) return@launch
            requireContext().toast(
                if (success) R.string.mneko_ui_deploy_done else R.string.mneko_ui_deploy_failed,
            )
            build()
        }
    }
}
