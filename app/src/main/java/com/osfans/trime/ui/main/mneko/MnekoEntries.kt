/*
 * SPDX-FileCopyrightText: 2025 Mneko contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.osfans.trime.ui.main.mneko

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.osfans.trime.R
import com.osfans.trime.ui.main.NavigationRoute

/** 首页与设置页共用的入口清单，顺序即原型中的展示顺序。 */
object MnekoEntries {
    data class Entry(
        @DrawableRes val icon: Int,
        @StringRes val title: Int,
        @StringRes val description: Int,
        /** 配置向导是独立 Activity，不参与导航图，由入口处直接启动。 */
        val wizard: Boolean = false,
        val route: () -> NavigationRoute,
    )

    val input =
        listOf(
            Entry(R.drawable.ic_round_view_list_24, R.string.mneko_ui_entry_scheme, R.string.mneko_ui_entry_scheme_desc) { NavigationRoute.Scheme },
            Entry(R.drawable.ic_baseline_book_24, R.string.mneko_ui_entry_dict, R.string.mneko_ui_entry_dict_desc) { NavigationRoute.Dictionary },
            Entry(R.drawable.ic_baseline_sync_24, R.string.mneko_ui_entry_sync, R.string.mneko_ui_entry_sync_desc) { NavigationRoute.Profile },
        )

    val preferences =
        listOf(
            Entry(R.drawable.mneko_ic_spark, R.string.mneko, R.string.mneko_ui_entry_mneko_desc) { NavigationRoute.Mneko },
            Entry(R.drawable.ic_baseline_tune_24, R.string.general, R.string.mneko_ui_entry_general_desc) { NavigationRoute.General },
            Entry(R.drawable.ic_baseline_keyboard_24, R.string.virtual_keyboard, R.string.mneko_ui_entry_keyboard_desc) { NavigationRoute.VirtualKeyboard },
            Entry(R.drawable.ic_baseline_list_alt_24, R.string.candidates_window, R.string.mneko_ui_entry_candidate_desc) { NavigationRoute.CandidatesWindow },
            Entry(R.drawable.ic_clipboard_24, R.string.clipboard, R.string.mneko_ui_entry_clipboard_desc) { NavigationRoute.Clipboard },
        )

    val more =
        listOf(
            Entry(R.drawable.ic_baseline_color_lens_24, R.string.theme, R.string.mneko_ui_entry_theme_desc) { NavigationRoute.Theme },
            Entry(R.drawable.ic_baseline_more_horiz_24, R.string.advanced, R.string.mneko_ui_entry_advanced_desc) { NavigationRoute.Advanced },
            Entry(R.drawable.mneko_ic_code, R.string.developer, R.string.mneko_ui_entry_developer_desc) { NavigationRoute.Developer },
            Entry(R.drawable.mneko_ic_info, R.string.mneko_ui_entry_about, R.string.mneko_ui_entry_about_desc) { NavigationRoute.About },
            Entry(
                R.drawable.mneko_ic_check,
                R.string.mneko_ui_entry_wizard,
                R.string.mneko_ui_entry_wizard_desc,
                wizard = true,
            ) { NavigationRoute.Main },
        )
}
