/*
 * SPDX-FileCopyrightText: 2025 Mneko contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.osfans.trime.ui.main.settings.mneko

import android.content.Context
import android.view.Gravity
import android.view.ViewGroup
import androidx.annotation.StringRes
import androidx.recyclerview.widget.RecyclerView
import com.chad.library.adapter4.BaseQuickAdapter
import com.osfans.trime.R
import splitties.resources.styledColor
import splitties.views.backgroundColor
import splitties.views.dsl.core.Ui
import splitties.views.dsl.core.add
import splitties.views.dsl.core.horizontalLayout
import splitties.views.dsl.core.lParams
import splitties.views.dsl.core.textView
import splitties.views.dsl.core.wrapContent
import splitties.views.setPaddingDp

/** 条目的来源层，界面用它显示“精选/我的/材料库”标签。 */
enum class KaomojiTier(
    @StringRes val label: Int,
) {
    CURATED(R.string.mneko_kaomoji_section_curated),
    MINE(R.string.mneko_kaomoji_section_mine),
    LIBRARY(R.string.mneko_kaomoji_section_library),
}

data class KaomojiEntry(
    val text: String,
    val tier: KaomojiTier,
)

class MnekoKaomojiAdapter : BaseQuickAdapter<KaomojiEntry, MnekoKaomojiAdapter.ViewHolder>() {
    class ViewHolder(
        ui: EntryUi,
    ) : RecyclerView.ViewHolder(ui.root) {
        val text = ui.text
        val tier = ui.tier
    }

    override fun onCreateViewHolder(
        context: Context,
        parent: ViewGroup,
        viewType: Int,
    ): ViewHolder = ViewHolder(EntryUi(context))

    override fun onBindViewHolder(
        holder: ViewHolder,
        position: Int,
        item: KaomojiEntry?,
    ) {
        val entry = item ?: return
        holder.text.text = entry.text
        holder.tier.text = holder.itemView.context.getString(entry.tier.label)
    }

    class EntryUi(
        override val ctx: Context,
    ) : Ui {
        val text =
            textView {
                setPaddingDp(16, 14, 8, 14)
                textSize = 17f
            }

        val tier =
            textView {
                textSize = 12f
                setTextColor(styledColor(android.R.attr.textColorSecondary))
                setPaddingDp(0, 0, 16, 0)
            }

        override val root =
            horizontalLayout {
                gravity = Gravity.CENTER_VERTICAL
                backgroundColor = styledColor(android.R.attr.colorBackground)
                add(text, lParams(0, wrapContent) { weight = 1f })
                add(tier, lParams(wrapContent, wrapContent))
            }
    }
}
