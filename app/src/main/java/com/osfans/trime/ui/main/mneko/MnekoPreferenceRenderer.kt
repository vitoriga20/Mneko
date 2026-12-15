/*
 * SPDX-FileCopyrightText: 2025 Mneko contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.osfans.trime.ui.main.mneko

import android.text.InputType
import androidx.preference.DialogPreference
import androidx.preference.EditTextPreference
import androidx.preference.ListPreference
import androidx.preference.MultiSelectListPreference
import androidx.preference.Preference
import androidx.preference.PreferenceCategory
import androidx.preference.PreferenceGroup
import androidx.preference.SeekBarPreference
import androidx.preference.TwoStatePreference
import com.osfans.trime.ui.main.settings.DialogSeekBarPreference

/**
 * 把现有 Preference 定义直接渲染成纸感卡片，避免每个页面重写一套控件。
 * 值的写入仍然走 Preference 自身，保证依赖、监听与持久化行为不变。
 */
class MnekoPreferenceRenderer(
    private val page: MnekoPage,
    private val onChanged: () -> Unit,
) {
    fun render(screen: Preference?) {
        if (screen !is PreferenceGroup) return
        val loose = mutableListOf<Preference>()
        for (index in 0 until screen.preferenceCount) {
            val preference = screen.getPreference(index)
            if (preference is PreferenceCategory) {
                renderCard(loose)
                loose.clear()
                if (preference.isVisible) {
                    page.section(preference.title ?: "", null)
                    val items = (0 until preference.preferenceCount).map { preference.getPreference(it) }
                    renderCard(items)
                }
            } else {
                loose.add(preference)
            }
        }
        renderCard(loose)
    }

    private fun renderCard(preferences: List<Preference>) {
        val visible = preferences.filter { it.isVisible && !it.title.isNullOrBlank() }
        if (visible.isEmpty()) return
        page.card {
            visible.forEachIndexed { index, preference ->
                if (index > 0) addView(page.hairline())
                renderRow(preference, this)
            }
        }
    }

    private fun renderRow(preference: Preference, card: android.widget.LinearLayout) {
        val title = preference.title ?: return
        val desc = preference.summary?.toString()?.takeIf { it.isNotBlank() }
        when (preference) {
            is TwoStatePreference -> {
                page.toggleRow(
                    title = title,
                    desc = desc,
                    checked = preference.isChecked,
                    enabled = preference.isEnabled,
                    target = card,
                ) { checked ->
                    preference.isChecked = checked
                    onChanged()
                }
            }

            is DialogSeekBarPreference -> {
                val value = preference.currentValue
                val unit = preference.unit.trim()
                page.rangeRow(
                    title = title,
                    desc = sliderSummary(desc, value, unit),
                    value = value,
                    min = preference.min,
                    max = preference.max,
                    step = preference.step.coerceAtLeast(1),
                    unit = unit,
                    enabled = preference.isEnabled,
                    target = card,
                ) { newValue ->
                    preference.updateValue(newValue)
                }
            }

            is SeekBarPreference -> {
                val step = preference.seekBarIncrement.coerceAtLeast(1)
                page.rangeRow(
                    title = title,
                    desc = sliderSummary(desc, preference.value, ""),
                    value = preference.value,
                    min = preference.min,
                    max = preference.max,
                    step = step,
                    unit = "",
                    enabled = preference.isEnabled,
                    target = card,
                ) { value ->
                    preference.value = value
                }
            }

            is ListPreference -> {
                val entries = preference.entries ?: emptyArray()
                val values = preference.entryValues ?: emptyArray()
                val options = values.mapIndexed { index, value ->
                    value.toString() to (entries.getOrNull(index) ?: value)
                }
                // summary 通常就是当前选项文本，右侧已显示当前值，避免同一行重复
                val currentLabel = preference.entry?.toString()?.filterNot { it.isWhitespace() }
                page.selectRow(
                    title = title,
                    desc = desc?.takeIf { it.filterNot { ch -> ch.isWhitespace() } != currentLabel },
                    options = options,
                    selected = preference.value.orEmpty(),
                    enabled = preference.isEnabled,
                    target = card,
                ) { value ->
                    preference.value = value
                    onChanged()
                }
            }

            is MultiSelectListPreference, is EditTextPreference, is DialogPreference -> {
                page.actionRow(
                    title = title,
                    desc = desc,
                    enabled = preference.isEnabled,
                    target = card,
                ) {
                    preference.performClick()
                    onChanged()
                }
            }

            else -> {
                page.actionRow(
                    title = title,
                    desc = desc,
                    enabled = preference.isEnabled,
                    target = card,
                ) {
                    preference.performClick()
                    onChanged()
                }
            }
        }
    }

    private fun EditTextPreference.inputHint(): Int = InputType.TYPE_CLASS_TEXT

    /** 滑块的 summary 往往就是当前数值本身，右侧已经显示数值，避免同一行重复。 */
    private fun sliderSummary(summary: String?, value: Int, unit: String): String? {
        val text = summary?.trim().takeUnless { it.isNullOrEmpty() } ?: return null
        val compact = text.filterNot { it.isWhitespace() }
        val shown = "$value$unit".filterNot { it.isWhitespace() }
        val duplicated = setOf(shown, "$shown%", "$value%", "$value")
        return text.takeIf { compact !in duplicated }
    }
}
