/*
 * SPDX-FileCopyrightText: 2025 Mneko contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.osfans.trime.ui.main.mneko

import android.content.Context
import android.graphics.Color
import android.util.AttributeSet
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.core.view.setPadding
import com.osfans.trime.R

enum class MnekoTab(
    @StringRes val labelRes: Int,
    @DrawableRes val iconRes: Int,
) {
    HOME(R.string.mneko_ui_tab_home, R.drawable.mneko_ic_home),
    INPUT(R.string.mneko_ui_tab_input, R.drawable.ic_baseline_keyboard_24),
    MNEKO(R.string.mneko_ui_tab_mneko, R.drawable.mneko_ic_spark),
    SETTINGS(R.string.mneko_ui_tab_settings, R.drawable.ic_baseline_settings_24),
}

/**
 * 底部四页导航：激活项使用强调色并在顶部画出短横线，与原型保持一致。
 */
class MnekoBottomBar
@JvmOverloads
constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : LinearLayout(context, attrs) {
    private val items = mutableMapOf<MnekoTab, Item>()

    private var onTabSelected: ((MnekoTab) -> Unit)? = null

    private class Item(
        val container: FrameLayout,
        val icon: ImageView,
        val label: TextView,
        val indicator: View,
    )

    init {
        orientation = HORIZONTAL
        setBackgroundResource(R.drawable.mneko_bg_nav)
        MnekoTab.entries.forEach { tab -> addTab(tab) }
    }

    fun setOnTabSelected(block: (MnekoTab) -> Unit) {
        onTabSelected = block
    }

    fun setActive(tab: MnekoTab) {
        items.forEach { (key, item) ->
            val active = key == tab
            val color = context.mnekoColor(if (active) R.color.mneko_accent else R.color.mneko_muted)
            item.icon.setColorFilter(color)
            item.label.setTextColor(color)
            item.label.typeface = context.mnekoTypeface(bold = active)
            item.indicator.setBackgroundColor(if (active) context.mnekoColor(R.color.mneko_accent) else Color.TRANSPARENT)
        }
    }

    private fun addTab(tab: MnekoTab) {
        val container = FrameLayout(context).apply {
            isClickable = true
            isFocusable = true
            setOnClickListener {
                setActive(tab)
                onTabSelected?.invoke(tab)
            }
        }
        val column = LinearLayout(context).apply {
            orientation = VERTICAL
            gravity = Gravity.CENTER
        }
        val icon = ImageView(context).apply {
            setImageResource(tab.iconRes)
            setColorFilter(context.mnekoColor(R.color.mneko_muted))
        }
        column.addView(icon, LinearLayout.LayoutParams(context.mnekoPx(R.dimen.mneko_nav_icon), context.mnekoPx(R.dimen.mneko_nav_icon)))
        val label = TextView(context).apply {
            text = context.getString(tab.labelRes)
            setTextSize(TypedValue.COMPLEX_UNIT_PX, context.mnekoSp(R.dimen.mneko_text_caption))
            setTextColor(context.mnekoColor(R.color.mneko_muted))
            typeface = context.mnekoTypeface()
            gravity = Gravity.CENTER
            includeFontPadding = false
        }
        column.addView(label, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            topMargin = context.mnekoPx(R.dimen.mneko_space_1) + context.mnekoPx(R.dimen.mneko_space_1) / 2
        })
        container.addView(column, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT, Gravity.CENTER))
        val indicator = View(context).apply {
            setBackgroundColor(Color.TRANSPARENT)
        }
        container.addView(indicator, FrameLayout.LayoutParams(context.mnekoPx(R.dimen.mneko_nav_indicator_width), context.mnekoPx(R.dimen.mneko_nav_indicator_height), Gravity.TOP or Gravity.CENTER_HORIZONTAL))
        addView(
            container,
            LinearLayout.LayoutParams(
                0,
                context.mnekoPx(R.dimen.mneko_nav_height),
                1f,
            ),
        )
        items[tab] = Item(container, icon, label, indicator)
    }
}
