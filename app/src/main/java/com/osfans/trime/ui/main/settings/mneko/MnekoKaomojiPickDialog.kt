/*
 * SPDX-FileCopyrightText: 2025 Mneko contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.osfans.trime.ui.main.settings.mneko

import android.app.Dialog
import android.content.Context
import android.os.Bundle
import android.view.ViewGroup
import android.widget.LinearLayout
import androidx.core.os.bundleOf
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.DialogFragment
import androidx.lifecycle.lifecycleScope
import com.chad.library.adapter4.BaseQuickAdapter
import com.osfans.trime.R
import com.osfans.trime.data.prefs.AppPrefs
import com.osfans.trime.mneko.KaomojiCategory
import com.osfans.trime.mneko.emotion.Mood
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import splitties.resources.styledColor
import splitties.views.backgroundColor
import splitties.views.dsl.core.Ui
import splitties.views.dsl.core.add
import splitties.views.dsl.core.editText
import splitties.views.dsl.core.lParams
import splitties.views.dsl.core.matchParent
import splitties.views.dsl.core.textView
import splitties.views.dsl.core.verticalLayout
import splitties.views.dsl.core.wrapContent
import splitties.views.dsl.recyclerview.recyclerView
import splitties.views.recyclerview.verticalLayoutManager
import splitties.views.setPaddingDp

/** 分类列表里的一个情绪，只用于「从其他分类选择」的浏览层。 */
private data class PickCategory(
    val mood: Mood,
    val name: String,
    val count: Int,
)

/**
 * 从其他情绪分类里挑一条颜文字，替代手动输入。
 *
 * 两级结构：先列其他分类，选中后进入该类条目列表，点任意条目即回传结果并关闭。
 * 当前分类自身被排除，避免自己挑自己（添加会命中重复校验）。
 * 结果经 Fragment Result 回传，宿主在 [RESULT_KEY] 上接收，
 * 不依赖 dialog 实例引用，配置变更后也不会丢回调。
 */
class MnekoKaomojiPickDialog : DialogFragment() {
    private val ui by lazy { PickUi(requireContext()) }
    private val categoryAdapter = PickCategoryAdapter()
    private val entryAdapter = MnekoKaomojiAdapter()

    private var snapshot: MnekoKaomojiRepository.Snapshot? = null
    private var entries: List<KaomojiEntry> = emptyList()

    private val excludeMood: Mood
        get() = Mood.fromConfig(requireArguments().getString(ARG_EXCLUDE).orEmpty()) ?: Mood.NEUTRAL

    /**
     * 自定义 Dialog 时 Fragment 没有自己的视图，[onViewCreated] 不会回调，
     * 因此初始化必须紧跟在 `setContentView` 之后。
     */
    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog =
        Dialog(requireContext()).apply {
            setContentView(ui.root)
            setup()
        }

    override fun onStart() {
        super.onStart()
        // window 尺寸只能在 STARTED 之后可靠设置，onCreateDialog 里设置会被主题覆盖
        dialog?.window?.setLayout(
            ViewGroup.LayoutParams.MATCH_PARENT,
            (resources.displayMetrics.heightPixels * DIALOG_HEIGHT_RATIO).toInt(),
        )
    }

    private fun setup() {
        ui.back.setOnClickListener { showCategories() }
        ui.search.doAfterTextChanged { applyFilter(it?.toString().orEmpty()) }
        categoryAdapter.setOnItemClickListener { _, _, position ->
            categoryAdapter.getItem(position)?.let { showCategory(it.mood) }
        }
        entryAdapter.setOnItemClickListener { _, _, position ->
            val entry = entryAdapter.getItem(position) ?: return@setOnItemClickListener
            parentFragmentManager.setFragmentResult(RESULT_KEY, bundleOf(RESULT_TEXT to entry.text))
            dismiss()
        }
        showCategories()
        load()
    }

    private fun load() {
        val overlay = AppPrefs.defaultInstance().mneko.kaomojiOverlay()
        val context = requireContext()
        lifecycleScope.launch {
            val loaded =
                withContext(Dispatchers.IO) {
                    MnekoKaomojiRepository.snapshot(context, overlay)
                }
            if (!isAdded) return@launch
            snapshot = loaded
            categoryAdapter.submitList(
                loaded.catalog
                    .filter { it.mood != excludeMood }
                    .map { category ->
                        PickCategory(category.mood, category.nameZh, poolSize(loaded, category))
                    },
            )
            ui.empty.isVisible = categoryAdapter.itemCount == 0
        }
    }

    private fun poolSize(
        loaded: MnekoKaomojiRepository.Snapshot,
        category: KaomojiCategory,
    ): Int {
        val pool = loaded.pools[category.mood.configName] ?: return 0
        return pool.curated.size + pool.mine.size + pool.library.size
    }

    private fun showCategories() {
        ui.title.setText(R.string.mneko_kaomoji_pick_from_library)
        ui.back.isVisible = false
        ui.search.isVisible = false
        ui.search.text?.clear()
        ui.list.adapter = categoryAdapter
        // 首次进入时分类还在后台解析，先不显示空态，等加载完再判断
        ui.empty.isVisible = false
    }

    private fun showCategory(mood: Mood) {
        val loaded = snapshot ?: return
        val category = loaded.catalog.firstOrNull { it.mood == mood }
        ui.title.text = category?.nameZh ?: mood.configName
        ui.back.isVisible = true
        ui.search.isVisible = true
        ui.search.text?.clear()
        ui.list.adapter = entryAdapter
        val pool = loaded.pools[mood.configName]
        entries =
            buildList {
                pool?.curated.orEmpty().forEach { add(KaomojiEntry(it, KaomojiTier.CURATED)) }
                pool?.mine.orEmpty().forEach { add(KaomojiEntry(it, KaomojiTier.MINE)) }
                pool?.library.orEmpty().forEach { add(KaomojiEntry(it, KaomojiTier.LIBRARY)) }
            }
        applyFilter("")
    }

    private fun applyFilter(query: String) {
        val keyword = query.trim()
        val filtered =
            if (keyword.isEmpty()) {
                entries
            } else {
                entries.filter { it.text.contains(keyword, ignoreCase = true) }
            }
        entryAdapter.submitList(filtered)
        ui.empty.isVisible = filtered.isEmpty()
    }

    companion object {
        const val RESULT_KEY = "mneko_kaomoji_pick"
        const val RESULT_TEXT = "text"

        private const val ARG_EXCLUDE = "exclude"
        private const val DIALOG_HEIGHT_RATIO = 0.75f

        fun newInstance(excludeMood: Mood): MnekoKaomojiPickDialog =
            MnekoKaomojiPickDialog().apply {
                arguments = bundleOf(ARG_EXCLUDE to excludeMood.configName)
            }
    }
}

/** 浏览层：标题 + 返回 + 搜索 + 列表，两级共用同一套控件。 */
private class PickUi(
    override val ctx: Context,
) : Ui {
    val title =
        textView {
            setPaddingDp(20, 16, 8, 8)
            textSize = 18f
            setTextColor(styledColor(android.R.attr.textColorPrimary))
        }

    val back =
        textView {
            setPaddingDp(20, 4, 20, 12)
            textSize = 14f
            setText(R.string.mneko_kaomoji_pick_all)
            setTextColor(styledColor(android.R.attr.colorAccent))
        }

    val search =
        editText {
            hint = ctx.getString(R.string.mneko_kaomoji_search_hint)
            setSingleLine()
            setPaddingDp(20, 8, 20, 8)
        }

    val list =
        recyclerView {
            layoutManager = verticalLayoutManager()
            clipToPadding = false
        }

    val empty =
        textView {
            setPaddingDp(20, 24, 20, 24)
            textSize = 14f
            text = ctx.getString(R.string.mneko_kaomoji_empty)
            setTextColor(styledColor(android.R.attr.textColorSecondary))
        }

    override val root =
        verticalLayout {
            orientation = LinearLayout.VERTICAL
            backgroundColor = styledColor(android.R.attr.colorBackground)
            add(title, lParams(matchParent, wrapContent))
            add(back, lParams(matchParent, wrapContent))
            add(search, lParams(matchParent, wrapContent))
            add(empty, lParams(matchParent, wrapContent))
            add(list, lParams(matchParent, 0) { weight = 1f })
        }
}

/** 分类行：名称 + 条数，点击进入该类条目列表。 */
private class PickCategoryAdapter : BaseQuickAdapter<PickCategory, PickCategoryAdapter.ViewHolder>() {
    class ViewHolder(
        ui: CategoryUi,
    ) : androidx.recyclerview.widget.RecyclerView.ViewHolder(ui.root) {
        val name = ui.name
        val count = ui.count
    }

    override fun onCreateViewHolder(
        context: Context,
        parent: ViewGroup,
        viewType: Int,
    ): ViewHolder = ViewHolder(CategoryUi(context))

    override fun onBindViewHolder(
        holder: ViewHolder,
        position: Int,
        item: PickCategory?,
    ) {
        val category = item ?: return
        holder.name.text = category.name
        holder.count.text = holder.itemView.context.getString(R.string.mneko_kaomoji_count, category.count)
    }

    class CategoryUi(
        override val ctx: Context,
    ) : Ui {
        val name =
            textView {
                setPaddingDp(20, 14, 20, 2)
                textSize = 16f
                setTextColor(styledColor(android.R.attr.textColorPrimary))
            }

        val count =
            textView {
                setPaddingDp(20, 0, 20, 14)
                textSize = 12f
                setTextColor(styledColor(android.R.attr.textColorSecondary))
            }

        override val root =
            verticalLayout {
                orientation = LinearLayout.VERTICAL
                backgroundColor = styledColor(android.R.attr.colorBackground)
                add(name, lParams(matchParent, wrapContent))
                add(count, lParams(matchParent, wrapContent))
            }
    }
}
