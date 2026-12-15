/*
 * SPDX-FileCopyrightText: 2025 Mneko contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.osfans.trime.ui.main.settings.mneko

import android.content.Context
import android.view.Gravity
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import com.google.android.material.floatingactionbutton.FloatingActionButton
import com.osfans.trime.R
import splitties.dimensions.dp
import splitties.resources.drawable
import splitties.resources.styledColor
import splitties.views.backgroundColor
import splitties.views.bottomPadding
import splitties.views.dsl.coordinatorlayout.coordinatorLayout
import splitties.views.dsl.coordinatorlayout.defaultLParams
import splitties.views.dsl.core.Ui
import splitties.views.dsl.core.add
import splitties.views.dsl.core.editText
import splitties.views.dsl.core.frameLayout
import splitties.views.dsl.core.lParams
import splitties.views.dsl.core.margin
import splitties.views.dsl.core.matchParent
import splitties.views.dsl.core.textView
import splitties.views.dsl.core.verticalLayout
import splitties.views.dsl.core.view
import splitties.views.dsl.core.wrapContent
import splitties.views.dsl.recyclerview.recyclerView
import splitties.views.gravityEndBottom
import splitties.views.imageDrawable
import splitties.views.recyclerview.verticalLayoutManager
import splitties.views.setPaddingDp

/**
 * 单个情绪的条目浏览界面：标题、搜索框、列表与添加按钮。
 *
 * 列表由 RecyclerView 承担，只有可见项才会布局，几千条也不会一次性创建视图。
 */
class MnekoKaomojiDetailUi(
    override val ctx: Context,
) : Ui {
    val header =
        textView {
            setPaddingDp(16, 12, 16, 4)
            textSize = 14f
            setTextColor(styledColor(android.R.attr.textColorSecondary))
        }

    val search =
        editText {
            hint = ctx.getString(R.string.mneko_kaomoji_search_hint)
            setSingleLine()
            setPaddingDp(16, 8, 16, 8)
        }

    val list =
        recyclerView {
            layoutManager = verticalLayoutManager()
            clipToPadding = false
        }

    val empty =
        textView {
            text = ctx.getString(R.string.mneko_kaomoji_empty)
            gravity = Gravity.CENTER
            isVisible = false
        }

    val fab =
        view(::FloatingActionButton) {
            imageDrawable =
                drawable(R.drawable.ic_baseline_add_24)!!.apply {
                    setTint(styledColor(android.R.attr.colorForegroundInverse))
                }
        }

    override val root =
        coordinatorLayout {
            backgroundColor = styledColor(android.R.attr.colorBackground)
            add(
                verticalLayout {
                    add(header, lParams(matchParent, wrapContent))
                    add(search, lParams(matchParent, wrapContent))
                    add(
                        frameLayout {
                            add(list, FrameLayout.LayoutParams(matchParent, matchParent))
                            add(empty, FrameLayout.LayoutParams(matchParent, matchParent))
                        },
                        lParams(matchParent, 0) { weight = 1f },
                    )
                },
                defaultLParams {
                    width = matchParent
                    height = matchParent
                },
            )
            add(
                fab,
                defaultLParams {
                    gravity = gravityEndBottom
                    margin = dp(16)
                },
            )
        }

    init {
        // 全面屏手势与三键导航都要避让，否则底部条目和添加按钮会被系统栏盖住
        ViewCompat.setOnApplyWindowInsetsListener(root) { _, insets ->
            val navBars = insets.getInsets(WindowInsetsCompat.Type.navigationBars())
            fab.updateLayoutParams<ViewGroup.MarginLayoutParams> {
                bottomMargin = navBars.bottom + ctx.dp(16)
            }
            list.bottomPadding = navBars.bottom
            insets
        }
    }
}
