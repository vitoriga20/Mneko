/*
 * SPDX-FileCopyrightText: 2025 Mneko contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.osfans.trime.ui.main.settings.mneko

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.PopupMenu
import androidx.appcompat.app.AlertDialog
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import androidx.navigation.toRoute
import com.osfans.trime.R
import com.osfans.trime.data.prefs.AppPrefs
import com.osfans.trime.mneko.KaomojiCategory
import com.osfans.trime.mneko.KaomojiEditError
import com.osfans.trime.mneko.KaomojiEditLimits
import com.osfans.trime.mneko.KaomojiRules
import com.osfans.trime.mneko.MnekoKaomojiOverlay
import com.osfans.trime.mneko.emotion.Mood
import com.osfans.trime.ui.main.NavigationRoute
import com.osfans.trime.util.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import splitties.dimensions.dp

/**
 * 单个情绪的颜文字列表：按“精选 → 我的 → 材料库”顺序展示，长按删除自己的或禁用内置的。
 *
 * 被禁用的条目不会出现在这里，统一通过总览页的「恢复全部禁用」找回，
 * 避免在同一页里再引入“显示已禁用”的筛选状态。
 */
class MnekoKaomojiDetailFragment : Fragment() {
    private val ui by lazy { MnekoKaomojiDetailUi(requireContext()) }
    private val adapter = MnekoKaomojiAdapter()

    private var mood: Mood = Mood.HAPPY
    private var limits: KaomojiEditLimits = KaomojiEditLimits(0, 0, 0)
    private var entries: List<KaomojiEntry> = emptyList()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View = ui.root

    override fun onViewCreated(
        view: View,
        savedInstanceState: Bundle?,
    ) {
        super.onViewCreated(view, savedInstanceState)
        mood =
            findNavController().currentBackStackEntry
                ?.toRoute<NavigationRoute.MnekoKaomojiDetail>()
                ?.mood
                ?.let(Mood::fromConfig)
                ?: Mood.HAPPY
        ui.list.adapter = adapter
        ui.search.doAfterTextChanged { applyFilter(it?.toString().orEmpty()) }
        ui.fab.setOnClickListener { showAddDialog() }
        adapter.setOnItemLongClickListener { _, itemView, position ->
            val entry = adapter.getItem(position) ?: return@setOnItemLongClickListener false
            showEntryMenu(itemView, entry)
            true
        }
        // 「从其他分类选择」通过 Fragment Result 回传，避免持有 dialog 实例
        childFragmentManager.setFragmentResultListener(
            MnekoKaomojiPickDialog.RESULT_KEY,
            viewLifecycleOwner,
        ) { _, bundle ->
            val text = bundle.getString(MnekoKaomojiPickDialog.RESULT_TEXT) ?: return@setFragmentResultListener
            addEntry(text)
        }
        load()
    }

    private fun load() {
        val overlay = AppPrefs.defaultInstance().mneko.kaomojiOverlay()
        val context = requireContext()
        lifecycleScope.launch {
            val snapshot =
                withContext(Dispatchers.IO) {
                    MnekoKaomojiRepository.snapshot(context, overlay)
                }
            if (!isAdded) return@launch
            limits = snapshot.limits
            val category = snapshot.catalog.firstOrNull { it.mood == mood }
            val pool = snapshot.pools[mood.configName]
            entries =
                buildList {
                    pool?.curated.orEmpty().forEach { add(KaomojiEntry(it, KaomojiTier.CURATED)) }
                    pool?.mine.orEmpty().forEach { add(KaomojiEntry(it, KaomojiTier.MINE)) }
                    pool?.library.orEmpty().forEach { add(KaomojiEntry(it, KaomojiTier.LIBRARY)) }
                }
            ui.header.text = headerText(snapshot.modelLabels, category, entries.size)
            applyFilter(ui.search.text?.toString().orEmpty())
        }
    }

    private fun headerText(
        modelLabels: Set<Mood>,
        category: KaomojiCategory?,
        count: Int,
    ): String =
        buildList {
            add(category?.nameZh ?: mood.configName)
            add(
                getString(
                    if (mood in modelLabels) R.string.mneko_kaomoji_model_supported else R.string.mneko_kaomoji_rules_only,
                ),
            )
            add(getString(R.string.mneko_kaomoji_count, count))
        }.joinToString(" · ")

    private fun applyFilter(query: String) {
        val keyword = query.trim()
        val filtered =
            if (keyword.isEmpty()) {
                entries
            } else {
                entries.filter { it.text.contains(keyword, ignoreCase = true) }
            }
        adapter.submitList(filtered)
        ui.empty.isVisible = filtered.isEmpty()
    }

    private fun showEntryMenu(
        anchor: View,
        entry: KaomojiEntry,
    ) {
        val overlay = AppPrefs.defaultInstance().mneko.kaomojiOverlay()
        val popup = PopupMenu(requireContext(), anchor)
        val deleteId = 0
        val hideId = 1
        if (entry.tier == KaomojiTier.MINE) {
            popup.menu.add(0, deleteId, 0, R.string.mneko_kaomoji_delete)
        } else {
            popup.menu.add(0, hideId, 0, R.string.mneko_kaomoji_disable)
        }
        popup.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                deleteId -> {
                    persist(overlay.remove(mood, entry.text))
                    requireContext().toast(R.string.mneko_kaomoji_deleted)
                }
                hideId -> {
                    val outcome = overlay.hide(entry.text, limits)
                    if (outcome.isSuccess) {
                        persist(outcome.overlay)
                        requireContext().toast(R.string.mneko_kaomoji_hidden)
                    } else {
                        requireContext().toast(errorText(outcome.error))
                    }
                }
            }
            true
        }
        popup.show()
    }

    private fun showAddDialog() {
        val input =
            EditText(requireContext()).apply {
                setSingleLine()
                hint = getString(R.string.mneko_kaomoji_add_hint, KaomojiRules.MAX_CODE_POINTS)
            }
        val container =
            FrameLayout(requireContext()).apply {
                val horizontal = requireContext().dp(16)
                setPadding(horizontal, 0, horizontal, 0)
                addView(input, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT))
            }
        AlertDialog.Builder(requireContext())
            .setTitle(R.string.mneko_kaomoji_add)
            .setView(container)
            .setNeutralButton(R.string.mneko_kaomoji_pick_from_library) { _, _ -> openPicker() }
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(android.R.string.ok) { _, _ -> addEntry(input.text.toString()) }
            .show()
    }

    /** 打开「从其他分类选择」，挑中的条目会和手动输入走同一套添加与校验。 */
    private fun openPicker() {
        MnekoKaomojiPickDialog.newInstance(mood).show(childFragmentManager, PICK_TAG)
    }

    private fun addEntry(text: String) {
        val overlay = AppPrefs.defaultInstance().mneko.kaomojiOverlay()
        val outcome = overlay.add(mood, text, limits)
        if (outcome.isSuccess) {
            persist(outcome.overlay)
            requireContext().toast(R.string.mneko_kaomoji_added)
        } else {
            requireContext().toast(errorText(outcome.error))
        }
    }

    private fun persist(overlay: MnekoKaomojiOverlay) {
        AppPrefs.defaultInstance().mneko.saveKaomojiOverlay(overlay)
        load()
    }

    private fun errorText(error: KaomojiEditError?): Int =
        when (error) {
            KaomojiEditError.BLANK -> R.string.mneko_kaomoji_error_blank
            KaomojiEditError.TOO_LONG -> R.string.mneko_kaomoji_error_too_long
            KaomojiEditError.EMOJI -> R.string.mneko_kaomoji_error_emoji
            KaomojiEditError.DUPLICATE -> R.string.mneko_kaomoji_error_duplicate
            KaomojiEditError.LIMIT -> R.string.mneko_kaomoji_error_limit
            null -> R.string.mneko_kaomoji_error_blank
        }

    private companion object {
        const val PICK_TAG = "mneko_kaomoji_pick"
    }
}
