/*
 * SPDX-FileCopyrightText: 2025 Mneko contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.osfans.trime.ui.main.mneko

import androidx.annotation.StringRes
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import com.osfans.trime.R
import com.osfans.trime.ui.main.NavigationRoute

data class MnekoHeader(
    @StringRes val kicker: Int,
    @StringRes val title: Int,
    @StringRes val description: Int,
)

/** 二级页面的标题、说明与英文提示词，集中定义避免各页各写一份。 */
object MnekoHeaders {
    fun of(destination: NavDestination?): MnekoHeader? {
        if (destination == null) return null
        return when {
            destination.hasRoute<NavigationRoute.General>() ->
                MnekoHeader(R.string.mneko_ui_kicker_general, R.string.general, R.string.mneko_ui_desc_general)
            destination.hasRoute<NavigationRoute.VirtualKeyboard>() ->
                MnekoHeader(R.string.mneko_ui_kicker_keyboard, R.string.virtual_keyboard, R.string.mneko_ui_desc_keyboard)
            destination.hasRoute<NavigationRoute.CandidatesWindow>() ->
                MnekoHeader(R.string.mneko_ui_kicker_candidate, R.string.candidates_window, R.string.mneko_ui_desc_candidate)
            destination.hasRoute<NavigationRoute.Theme>() ->
                MnekoHeader(R.string.mneko_ui_kicker_theme, R.string.theme, R.string.mneko_ui_desc_theme)
            destination.hasRoute<NavigationRoute.Clipboard>() ->
                MnekoHeader(R.string.mneko_ui_kicker_clipboard, R.string.clipboard, R.string.mneko_ui_desc_clipboard)
            destination.hasRoute<NavigationRoute.Advanced>() ->
                MnekoHeader(R.string.mneko_ui_kicker_advanced, R.string.advanced, R.string.mneko_ui_desc_advanced)
            destination.hasRoute<NavigationRoute.Developer>() ->
                MnekoHeader(R.string.mneko_ui_kicker_developer, R.string.developer, R.string.mneko_ui_desc_developer)
            destination.hasRoute<NavigationRoute.About>() ->
                MnekoHeader(R.string.mneko_ui_kicker_about, R.string.about, R.string.mneko_ui_desc_about)
            destination.hasRoute<NavigationRoute.Mneko>() ->
                MnekoHeader(R.string.mneko_ui_kicker_mneko_settings, R.string.mneko, R.string.mneko_ui_desc_mneko_settings)
            destination.hasRoute<NavigationRoute.Profile>() ->
                MnekoHeader(R.string.mneko_ui_kicker_sync, R.string.mneko_ui_entry_sync, R.string.mneko_ui_desc_sync)
            destination.hasRoute<NavigationRoute.MnekoKaomoji>() ->
                MnekoHeader(R.string.mneko_ui_kicker_kaomoji, R.string.mneko_kaomoji_library, R.string.mneko_ui_desc_kaomoji)
            destination.hasRoute<NavigationRoute.License>() ->
                MnekoHeader(R.string.mneko_ui_kicker_license, R.string.open_source_licenses, R.string.mneko_ui_desc_license)
            else -> null
        }
    }
}
