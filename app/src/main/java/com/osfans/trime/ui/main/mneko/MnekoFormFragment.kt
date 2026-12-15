/*
 * SPDX-FileCopyrightText: 2025 Mneko contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.osfans.trime.ui.main.mneko

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.navigation.fragment.findNavController
import androidx.preference.PreferenceFragmentCompat
import androidx.preference.PreferenceScreen

/**
 * 纸感设置页基类：保留 Preference 的取值、依赖与对话框逻辑，
 * 只把列表换成自绘的卡片版式。
 */
abstract class MnekoFormFragment : PreferenceFragmentCompat() {
    private lateinit var page: MnekoPage
    private var rendering = false

    final override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        // 继续让 Preference 框架完成自己的初始化，只把它的列表放在 0 高度容器里。
        val original = super.onCreateView(inflater, container, savedInstanceState)
        page = MnekoPage(requireContext())
        return FrameLayout(requireContext()).apply {
            if (original != null) {
                addView(original, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0))
            }
            addView(
                page.root,
                FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT),
            )
        }
    }

    final override fun onViewCreated(
        view: View,
        savedInstanceState: Bundle?,
    ) {
        super.onViewCreated(view, savedInstanceState)
        renderAll()
    }

    override fun setPreferenceScreen(preferenceScreen: PreferenceScreen?) {
        super.setPreferenceScreen(preferenceScreen)
        if (::page.isInitialized && view != null) renderAll()
    }

    /** 默认按导航目的地取标题，特殊页面可以覆写。 */
    protected open fun headerSpec(): MnekoHeader? = MnekoHeaders.of(findNavController().currentDestination)

    /** 子类异步填充内容后调用，重新按当前 Preference 树渲染。 */
    protected fun refreshContent() {
        renderAll()
    }

    private fun renderAll() {
        if (!::page.isInitialized || rendering) return
        rendering = true
        val scroll = page.root.scrollY
        page.reset()
        headerSpec()?.let { spec ->
            page.detailHeader(
                getString(spec.kicker),
                getString(spec.title),
                getString(spec.description),
            ) {
                findNavController().navigateUp()
            }
        }
        MnekoPreferenceRenderer(page) {
            view?.post { renderAll() }
        }.render(preferenceScreen)
        page.root.post { page.root.scrollTo(0, scroll) }
        rendering = false
    }
}
