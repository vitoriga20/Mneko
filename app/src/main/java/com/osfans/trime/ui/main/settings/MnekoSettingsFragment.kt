/*
 * SPDX-FileCopyrightText: 2025 Mneko contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.osfans.trime.ui.main.settings

import android.app.AlertDialog
import android.content.SharedPreferences
import android.widget.Toast
import androidx.navigation.fragment.findNavController
import androidx.preference.Preference
import androidx.preference.PreferenceScreen
import com.osfans.trime.R
import com.osfans.trime.data.prefs.AppPrefs
import com.osfans.trime.data.prefs.Mneko
import com.osfans.trime.data.prefs.PreferenceDelegateFragment
import com.osfans.trime.ui.main.NavigationRoute
import com.osfans.trime.util.navigateWithAnim

/**
 * 喵语设置页：改动写入覆盖层，输入法服务监听后防抖重载运行时，下一次输入即生效。
 *
 * 未改过的项沿用 assets 配置默认值，因此“恢复默认”只需要清掉覆盖键。
 */
class MnekoSettingsFragment : PreferenceDelegateFragment(AppPrefs.defaultInstance().mneko) {
    /** 阈值与占比调反时收敛成合法组合，保证页面显示与生效值一致。 */
    private val thresholdListener =
        SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            when (key) {
                Mneko.KAOMOJI_MIN_CONFIDENCE, Mneko.NEUTRAL_MAX_CONFIDENCE -> clampThresholds()
                Mneko.CURATED_WEIGHT, Mneko.MINE_WEIGHT -> clampWeights()
            }
        }

    override fun onPreferenceUiCreated(screen: PreferenceScreen) {
        AppPrefs.defaultInstance().mneko.dropPinnedDefaults()
        screen.addPreference(
            Preference(requireContext()).apply {
                key = KAOMOJI_ENTRY_KEY
                isPersistent = false
                isIconSpaceReserved = false
                isSingleLineTitle = false
                setTitle(R.string.mneko_kaomoji_library)
                setSummary(R.string.mneko_kaomoji_library_summary)
                setOnPreferenceClickListener {
                    findNavController().navigateWithAnim(NavigationRoute.MnekoKaomoji)
                    true
                }
            },
        )
        screen.addPreference(blockedAppsPreference())
        screen.addPreference(resetPreference())
    }

    override fun onResume() {
        super.onResume()
        preferenceManager.sharedPreferences
            ?.registerOnSharedPreferenceChangeListener(thresholdListener)
        updateBlockedAppsSummary()
    }

    override fun onPause() {
        preferenceManager.sharedPreferences
            ?.unregisterOnSharedPreferenceChangeListener(thresholdListener)
        super.onPause()
    }

    private fun resetPreference(): Preference = Preference(requireContext()).apply {
        isIconSpaceReserved = false
        setTitle(R.string.mneko_reset)
        setSummary(R.string.mneko_reset_summary)
        setOnPreferenceClickListener {
            AppPrefs.defaultInstance().mneko.reset()
            rebuildScreen()
            true
        }
    }

    /**
     * 「不追加的应用」入口。
     *
     * 候选来自输入法真正被唤起过的包名，加上出厂黑名单——后者可能从没在这台设备上出现过，
     * 不列出来用户就永远取消不掉。不枚举已安装应用，因此不涉及包可见性权限。
     */
    private fun blockedAppsPreference(): Preference = Preference(requireContext()).apply {
        key = BLOCKED_APPS_KEY
        isIconSpaceReserved = false
        isSingleLineTitle = false
        isPersistent = false
        setTitle(R.string.mneko_blocked_apps)
        // 建页面时 preferenceScreen 还没赋值，findPreference 拿不到，所以摘要在这里直接算
        summary = blockedAppsSummary()
        setOnPreferenceClickListener {
            showBlockedAppsDialog()
            true
        }
    }

    private fun blockedAppsSummary(): String {
        val count = AppPrefs.defaultInstance().mneko.blockedPackages().size
        return if (count == 0) {
            getString(R.string.mneko_blocked_apps_summary_none)
        } else {
            getString(R.string.mneko_blocked_apps_summary_count, count)
        }
    }

    private fun updateBlockedAppsSummary() {
        findPreference<Preference>(BLOCKED_APPS_KEY)?.summary = blockedAppsSummary()
    }

    private fun showBlockedAppsDialog() {
        val mneko = AppPrefs.defaultInstance().mneko
        val blocked = mneko.blockedPackages()
        val candidates = (mneko.recentApps() + blocked).distinct()
        if (candidates.isEmpty()) {
            Toast.makeText(requireContext(), R.string.mneko_blocked_apps_empty, Toast.LENGTH_LONG).show()
            return
        }
        val labels = Array<CharSequence>(candidates.size) { appLabel(candidates[it]) }
        val checked = BooleanArray(candidates.size) { candidates[it] in blocked }
        AlertDialog
            .Builder(requireContext())
            .setTitle(R.string.mneko_blocked_apps_dialog_title)
            .setMultiChoiceItems(labels, checked) { _, which, isChecked ->
                checked[which] = isChecked
            }.setPositiveButton(android.R.string.ok) { _, _ ->
                mneko.setBlockedPackages(candidates.filterIndexed { index, _ -> checked[index] })
                updateBlockedAppsSummary()
            }.setNeutralButton(R.string.mneko_blocked_apps_clear_history) { _, _ ->
                // 只清使用记录，已保存的黑名单不动
                mneko.clearRecentApps()
            }.setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    /** 应用名查不到（包不可见或已卸载）时退回显示包名，不抛异常。 */
    private fun appLabel(packageName: String): String =
        try {
            val manager = requireContext().packageManager
            val info = manager.getApplicationInfo(packageName, 0)
            val name = manager.getApplicationLabel(info).toString()
            if (name.isBlank() || name == packageName) packageName else "$name  ·  $packageName"
        } catch (_: Throwable) {
            packageName
        }

    private fun clampThresholds() {
        val mneko = AppPrefs.defaultInstance().mneko
        val min = mneko.kaomojiMinConfidence.getValue()
        val neutral = mneko.neutralMaxConfidence.getValue()
        if (neutral <= min) return
        mneko.neutralMaxConfidence.setValue(min)
        // 存储值被收敛后重建页面，滑块显示才会跟着变成实际生效值
        view?.post {
            if (isAdded) rebuildScreen()
        }
    }

    /** 精选与「我的」是两段独立概率，之和不得超过 100%，超出时压缩「我的」。 */
    private fun clampWeights() {
        val mneko = AppPrefs.defaultInstance().mneko
        val curated = mneko.curatedWeight.getValue()
        val mine = mneko.mineWeight.getValue()
        if (curated + mine <= Mneko.PERCENT_MAX) return
        mneko.mineWeight.setValue((Mneko.PERCENT_MAX - curated).coerceAtLeast(0))
        view?.post {
            if (isAdded) rebuildScreen()
        }
    }

    /** 清空覆盖值后按默认值重建整页，滑块与开关立即回到出厂状态。 */
    private fun rebuildScreen() {
        preferenceScreen =
            preferenceManager.createPreferenceScreen(requireContext()).also { screen ->
                AppPrefs.defaultInstance().mneko.createUi(screen)
                onPreferenceUiCreated(screen)
            }
    }

    private companion object {
        /** 跳转项不需要持久化，但需要稳定 key 以便页面重建时正确复用。 */
        const val KAOMOJI_ENTRY_KEY = "mneko_kaomoji_entry"

        /** 黑名单入口同理：key 只用于查找控件，真正的数据在 Mneko.BLOCKED_PACKAGES。 */
        const val BLOCKED_APPS_KEY = "mneko_blocked_apps_entry"
    }
}
