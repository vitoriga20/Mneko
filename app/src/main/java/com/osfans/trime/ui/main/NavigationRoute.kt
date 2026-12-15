/*
 * SPDX-FileCopyrightText: 2015 - 2025 Rime community
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.osfans.trime.ui.main

import android.os.Parcelable
import androidx.navigation.NavController
import androidx.navigation.createGraph
import androidx.navigation.fragment.fragment
import com.osfans.trime.R
import com.osfans.trime.ui.main.mneko.MnekoHomeFragment
import com.osfans.trime.ui.main.mneko.MnekoInputFragment
import com.osfans.trime.ui.main.mneko.MnekoLabFragment
import com.osfans.trime.ui.main.mneko.MnekoSettingsListFragment
import com.osfans.trime.ui.main.mneko.MnekoTestFragment
import com.osfans.trime.ui.main.mneko.MnekoSchemeFragment
import com.osfans.trime.ui.main.mneko.MnekoDictionaryFragment
import com.osfans.trime.ui.main.settings.AdvancedSettingsFragment
import com.osfans.trime.ui.main.settings.CandidatesSettingsFragment
import com.osfans.trime.ui.main.settings.ClipboardSettingsFragment
import com.osfans.trime.ui.main.settings.GeneralSettingsFragment
import com.osfans.trime.ui.main.settings.KeyboardSettingsFragment
import com.osfans.trime.ui.main.settings.MnekoSettingsFragment
import com.osfans.trime.ui.main.settings.mneko.MnekoKaomojiDetailFragment
import com.osfans.trime.ui.main.settings.mneko.MnekoKaomojiFragment
import com.osfans.trime.ui.main.settings.ProfileSettingsFragment
import com.osfans.trime.ui.main.settings.schema.SchemaListFragment
import com.osfans.trime.ui.main.settings.theme.ThemeSettingsFragment
import com.osfans.trime.ui.main.settings.userdict.UserDictionaryFragment
import kotlinx.parcelize.Parcelize
import kotlinx.serialization.Serializable

@Parcelize
sealed class NavigationRoute : Parcelable {

    @Serializable
    data object Main : NavigationRoute()

    @Serializable
    data object InputTab : NavigationRoute()

    @Serializable
    data object MnekoTab : NavigationRoute()

    @Serializable
    data object SettingsTab : NavigationRoute()

    @Serializable
    data object Test : NavigationRoute()

    @Serializable
    data object Scheme : NavigationRoute()

    @Serializable
    data object Dictionary : NavigationRoute()

    @Serializable
    data object SchemaList : NavigationRoute()

    @Serializable
    data object UserDict : NavigationRoute()

    @Serializable
    data object Profile : NavigationRoute()

    @Serializable
    data object Mneko : NavigationRoute()

    @Serializable
    data object MnekoKaomoji : NavigationRoute()

    /** [mood] 为 [com.osfans.trime.mneko.emotion.Mood.configName]。 */
    @Serializable
    data class MnekoKaomojiDetail(
        val mood: String,
    ) : NavigationRoute()

    @Serializable
    data object General : NavigationRoute()

    @Serializable
    data object VirtualKeyboard : NavigationRoute()

    @Serializable
    data object CandidatesWindow : NavigationRoute()

    @Serializable
    data object Theme : NavigationRoute()

    @Serializable
    data object Clipboard : NavigationRoute()

    @Serializable
    data object Advanced : NavigationRoute()

    @Serializable
    data object Developer : NavigationRoute()

    @Serializable
    data object About : NavigationRoute()

    @Serializable
    data object License : NavigationRoute()

    companion object {
        fun createGraph(controller: NavController) = controller.createGraph(Main) {
            val ctx = controller.context

            fragment<MnekoHomeFragment, Main> {
                label = ctx.getString(R.string.trime_app_name)
            }

            fragment<MnekoInputFragment, InputTab> {
                label = ctx.getString(R.string.mneko_ui_tab_input)
            }

            fragment<MnekoLabFragment, MnekoTab> {
                label = ctx.getString(R.string.mneko_ui_tab_mneko)
            }

            fragment<MnekoSettingsListFragment, SettingsTab> {
                label = ctx.getString(R.string.mneko_ui_tab_settings)
            }

            fragment<MnekoTestFragment, Test> {
                label = ctx.getString(R.string.mneko_ui_action_test)
            }

            fragment<MnekoSchemeFragment, Scheme> {
                label = ctx.getString(R.string.mneko_ui_entry_scheme)
            }

            fragment<MnekoDictionaryFragment, Dictionary> {
                label = ctx.getString(R.string.mneko_ui_entry_dict)
            }

            fragment<SchemaListFragment, SchemaList> {
                label = ctx.getString(R.string.schemata)
            }
            fragment<UserDictionaryFragment, UserDict> {
                label = ctx.getString(R.string.user_dictionary)
            }
            fragment<ProfileSettingsFragment, Profile> {
                label = ctx.getString(R.string.profile)
            }

            fragment<MnekoSettingsFragment, Mneko> {
                label = ctx.getString(R.string.mneko)
            }

            fragment<MnekoKaomojiFragment, MnekoKaomoji> {
                label = ctx.getString(R.string.mneko_kaomoji_library)
            }

            fragment<MnekoKaomojiDetailFragment, MnekoKaomojiDetail> {
                label = ctx.getString(R.string.mneko_kaomoji_library)
            }

            fragment<GeneralSettingsFragment, General> {
                label = ctx.getString(R.string.general)
            }
            fragment<KeyboardSettingsFragment, VirtualKeyboard> {
                label = ctx.getString(R.string.virtual_keyboard)
            }
            fragment<CandidatesSettingsFragment, CandidatesWindow> {
                label = ctx.getString(R.string.candidates_window)
            }
            fragment<ThemeSettingsFragment, Theme> {
                label = ctx.getString(R.string.theme)
            }
            fragment<ClipboardSettingsFragment, Clipboard> {
                label = ctx.getString(R.string.clipboard)
            }
            fragment<AdvancedSettingsFragment, Advanced> {
                label = ctx.getString(R.string.advanced)
            }
            fragment<DeveloperFragment, Developer> {
                label = ctx.getString(R.string.developer)
            }
            fragment<AboutFragment, About> {
                label = ctx.getString(R.string.about)
            }
            fragment<LicenseFragment, License> {
                label = ctx.getString(R.string.license)
            }
        }
    }
}
