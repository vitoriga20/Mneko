/*
 * SPDX-FileCopyrightText: 2025 Mneko contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.osfans.trime.ui.main.settings.mneko

import android.os.Bundle
import androidx.appcompat.app.AlertDialog
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import androidx.preference.Preference
import androidx.preference.PreferenceScreen
import com.osfans.trime.R
import com.osfans.trime.data.prefs.AppPrefs
import com.osfans.trime.mneko.emotion.Mood
import com.osfans.trime.ui.main.mneko.MnekoFormFragment
import com.osfans.trime.ui.main.NavigationRoute
import com.osfans.trime.util.addCategory
import com.osfans.trime.util.addPreference
import com.osfans.trime.util.navigateWithAnim
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 颜文字库总览：12 类情绪的规模、模型能力标注与自建条目入口。
 *
 * 这里只解析分类清单，分类文件在进入详情页时才读取，避免打开设置就卡住两万条。
 */
class MnekoKaomojiFragment : MnekoFormFragment() {
    private var loadedOnce = false

    override fun onCreatePreferences(
        savedInstanceState: Bundle?,
        rootKey: String?,
    ) {
        preferenceScreen = preferenceManager.createPreferenceScreen(requireContext())
        reload()
    }

    override fun onResume() {
        super.onResume()
        // 首次由 onCreatePreferences 触发，之后每次从详情页返回才刷新计数
        if (loadedOnce) reload() else loadedOnce = true
    }

    private fun reload() {
        val screen = preferenceScreen ?: return
        val overlay = AppPrefs.defaultInstance().mneko.kaomojiOverlay()
        lifecycleScope.launch {
            val snapshot =
                withContext(Dispatchers.IO) {
                    MnekoKaomojiRepository.snapshot(requireContext(), overlay)
                }
            if (!isAdded) return@launch
            render(screen, snapshot)
        }
    }

    private fun render(
        screen: PreferenceScreen,
        snapshot: MnekoKaomojiRepository.Snapshot,
    ) {
        screen.removeAll()
        val names = snapshot.catalog.associate { it.mood to it.nameZh }
        screen.addPreference(modelSummary(snapshot, names))
        for (category in snapshot.catalog) {
            val pool = snapshot.pools[category.mood.configName]
            val curated = pool?.curated?.size ?: 0
            val mine = pool?.mine?.size ?: 0
            val library = pool?.library?.size ?: 0
            val summary =
                buildList {
                    val parentMood = Mood.fromConfig(category.mood.parent.configName)
                    if (parentMood != null && parentMood != category.mood) {
                        names[parentMood]?.let { add(getString(R.string.mneko_kaomoji_belongs_to, it)) }
                    }
                    add(getString(R.string.mneko_kaomoji_count, curated + mine + library))
                    if (mine > 0) add(getString(R.string.mneko_kaomoji_mine_count, mine))
                    if (category.mood.isNeutral) add(getString(R.string.mneko_kaomoji_neutral_note))
                }.joinToString(" · ")
            screen.addPreference(
                title = category.nameZh,
                summary = summary,
            ) {
                findNavController().navigateWithAnim(
                    NavigationRoute.MnekoKaomojiDetail(category.mood.configName),
                )
            }
        }
        screen.addCategory(getString(R.string.mneko_kaomoji_manage)) {
            isIconSpaceReserved = false
            addPreference(
                title = getString(R.string.mneko_kaomoji_clear_mine),
                summary = getString(R.string.mneko_kaomoji_clear_mine_summary),
            ) {
                confirmClear(clearMine = true)
            }
            addPreference(
                title = getString(R.string.mneko_kaomoji_clear_hidden),
                summary = getString(R.string.mneko_kaomoji_clear_hidden_summary),
            ) {
                confirmClear(clearMine = false)
            }
        }
        refreshContent()
    }

    private fun modelSummary(
        snapshot: MnekoKaomojiRepository.Snapshot,
        names: Map<Mood, String>,
    ): Preference {
        val text =
            if (snapshot.modelLabels.isEmpty()) {
                getString(R.string.mneko_kaomoji_no_model)
            } else {
                getString(R.string.mneko_kaomoji_model_supported) +
                    "：" +
                    snapshot.modelLabels.sortedBy { it.ordinal }.joinToString("、") { names[it] ?: it.configName }
            }
        return Preference(requireContext()).apply {
            isIconSpaceReserved = false
            isSingleLineTitle = false
            isSelectable = false
            setTitle(R.string.mneko_kaomoji_model_supported)
            summary = text
        }
    }

    /**
     * 清空操作必须以「点击当下」的覆盖层为准，不能复用渲染时的快照：
     * 连续点两个清空项时，旧快照会把前一次的结果覆盖回去。
     */
    private fun confirmClear(clearMine: Boolean) {
        val (title, summary) =
            if (clearMine) {
                R.string.mneko_kaomoji_clear_mine to R.string.mneko_kaomoji_clear_mine_summary
            } else {
                R.string.mneko_kaomoji_clear_hidden to R.string.mneko_kaomoji_clear_hidden_summary
            }
        AlertDialog.Builder(requireContext())
            .setTitle(title)
            .setMessage(summary)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                val current = AppPrefs.defaultInstance().mneko.kaomojiOverlay()
                val updated = if (clearMine) current.clearMine() else current.clearHidden()
                AppPrefs.defaultInstance().mneko.saveKaomojiOverlay(updated)
                reload()
            }
            .show()
    }
}
