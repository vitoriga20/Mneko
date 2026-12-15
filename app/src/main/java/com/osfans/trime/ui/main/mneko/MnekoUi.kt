/*
 * SPDX-FileCopyrightText: 2025 Mneko contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.osfans.trime.ui.main.mneko

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.RippleDrawable
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import androidx.annotation.ColorRes
import androidx.annotation.DimenRes
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.core.view.setPadding
import androidx.core.widget.TextViewCompat
import com.osfans.trime.R
import com.osfans.trime.util.toast

internal fun Context.mnekoColor(@ColorRes id: Int): Int = ContextCompat.getColor(this, id)

internal fun Context.mnekoPx(@DimenRes id: Int): Int = resources.getDimensionPixelSize(id)

internal fun Context.mnekoSp(@DimenRes id: Int): Float = resources.getDimension(id)

internal fun Context.mnekoTypeface(mono: Boolean = false, bold: Boolean = false): Typeface {
    val base = if (mono) Typeface.MONOSPACE else Typeface.SANS_SERIF
    return if (bold) Typeface.create(base, Typeface.BOLD) else Typeface.create(base, Typeface.NORMAL)
}

internal fun rippled(context: Context, content: android.graphics.drawable.Drawable): RippleDrawable =
    RippleDrawable(
        ColorStateList.valueOf(mnekoRippleColor(context)),
        content,
        null,
    )

private fun mnekoRippleColor(context: Context): Int =
    context.mnekoColor(R.color.mneko_accent) and 0x33FFFFFF

/**
 * 墨青纸感页面构建器：原型里的版式、层级与组件都收敛在这里，
 * 各页面只描述内容，不再各自拼样式。
 */
class MnekoPage(
    val context: Context,
) {
    val content = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(
            context.mnekoPx(R.dimen.mneko_page_horizontal),
            0,
            context.mnekoPx(R.dimen.mneko_page_horizontal),
            context.mnekoPx(R.dimen.mneko_space_7),
        )
    }

    val root = ScrollView(context).apply {
        isFillViewport = true
        clipToPadding = false
        addView(content, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    }

    fun space(@DimenRes size: Int = R.dimen.mneko_space_4) {
        content.addView(View(context).apply {
            layoutParams = LinearLayout.LayoutParams(1, context.mnekoPx(size))
        })
    }

    fun text(
        text: CharSequence,
        @DimenRes size: Int = R.dimen.mneko_text_body,
        @ColorRes color: Int = R.color.mneko_ink,
        mono: Boolean = false,
        bold: Boolean = false,
        letterSpacing: Float = 0f,
    ): TextView = TextView(context).apply {
        this.text = text
        setTextSize(TypedValue.COMPLEX_UNIT_PX, context.mnekoSp(size))
        setTextColor(context.mnekoColor(color))
        typeface = context.mnekoTypeface(mono, bold)
        this.letterSpacing = letterSpacing
        includeFontPadding = false
    }

    fun eyebrow(label: CharSequence) {
        content.addView(
            text(
                label,
                R.dimen.mneko_text_caption,
                R.color.mneko_accent,
                mono = true,
                letterSpacing = 0.16f,
            ).apply {
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                ).apply { bottomMargin = context.mnekoPx(R.dimen.mneko_space_3) }
            },
        )
    }

    fun heroTitle(title: CharSequence) {
        content.addView(
            text(title, R.dimen.mneko_text_hero, R.color.mneko_ink, bold = true).apply {
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                )
            },
        )
    }

    fun description(desc: CharSequence) {
        content.addView(
            text(desc, R.dimen.mneko_text_small, R.color.mneko_muted).apply {
                setLineSpacing(context.mnekoSp(R.dimen.mneko_space_1) / 2f, 1f)
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                ).apply { topMargin = context.mnekoPx(R.dimen.mneko_space_3) }
            },
        )
    }

    /** 首页顶部的品牌栏：品牌字样 + 本地运行标记。 */
    fun brandHeader(localLabel: CharSequence) {
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val icon = ImageView(context).apply {
            setImageResource(R.drawable.mneko_ic_brand)
            setColorFilter(context.mnekoColor(R.color.mneko_accent))
        }
        row.addView(icon, LinearLayout.LayoutParams(context.mnekoPx(R.dimen.mneko_space_7), context.mnekoPx(R.dimen.mneko_space_7)))
        val brand = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        brand.addView(
            text(context.getString(R.string.mneko_ui_brand_name), R.dimen.mneko_text_body, R.color.mneko_ink, bold = true, letterSpacing = 0.12f),
        )
        brand.addView(
            text(context.getString(R.string.mneko_ui_brand_sub), R.dimen.mneko_text_micro, R.color.mneko_muted, mono = true, letterSpacing = 0.16f).apply {
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                ).apply { topMargin = context.mnekoPx(R.dimen.mneko_space_1) / 2 }
            },
        )
        row.addView(brand, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginStart = context.mnekoPx(R.dimen.mneko_space_2)
        })
        row.addView(
            text("● $localLabel", R.dimen.mneko_text_caption, R.color.mneko_accent, mono = false),
        )
        content.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = context.mnekoPx(R.dimen.mneko_space_4)
        })
    }

    fun divider() {
        content.addView(View(context).apply {
            setBackgroundColor(context.mnekoColor(R.color.mneko_line))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, context.mnekoPx(R.dimen.mneko_border)).apply {
                topMargin = context.mnekoPx(R.dimen.mneko_space_3)
                bottomMargin = context.mnekoPx(R.dimen.mneko_space_3)
            }
        })
    }

    /** 一级页面的大标题。 */
    fun primaryHeader(title: CharSequence, subtitle: CharSequence, kicker: CharSequence) {
        eyebrow(kicker)
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val copy = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        copy.addView(text(title, R.dimen.mneko_text_title, R.color.mneko_ink, bold = true))
        copy.addView(
            text(subtitle, R.dimen.mneko_text_small, R.color.mneko_muted).apply {
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                ).apply { topMargin = context.mnekoPx(R.dimen.mneko_space_1) }
            },
        )
        row.addView(copy, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        content.addView(row)
    }

    /** 二级详情页的标题栏，带返回键。 */
    fun detailHeader(kicker: CharSequence, title: CharSequence, subtitle: CharSequence, onBack: () -> Unit) {
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.TOP
        }
        val back = ImageView(context).apply {
            setImageResource(R.drawable.ic_baseline_arrow_back_24)
            setColorFilter(context.mnekoColor(R.color.mneko_ink))
            setPadding(context.mnekoPx(R.dimen.mneko_space_2))
            background = rippled(context, ColorDrawable(context.mnekoColor(R.color.mneko_transparent)))
            setOnClickListener { onBack() }
        }
        row.addView(back, LinearLayout.LayoutParams(context.mnekoPx(R.dimen.mneko_touch_min), context.mnekoPx(R.dimen.mneko_touch_min)))
        val copy = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(context.mnekoPx(R.dimen.mneko_space_2), context.mnekoPx(R.dimen.mneko_space_3), 0, 0)
        }
        copy.addView(
            text(kicker, R.dimen.mneko_text_micro, R.color.mneko_accent, mono = true, letterSpacing = 0.16f),
        )
        copy.addView(
            text(title, R.dimen.mneko_text_title, R.color.mneko_ink, bold = true).apply {
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                ).apply { topMargin = context.mnekoPx(R.dimen.mneko_space_1) }
            },
        )
        copy.addView(
            text(subtitle, R.dimen.mneko_text_small, R.color.mneko_muted).apply {
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                ).apply { topMargin = context.mnekoPx(R.dimen.mneko_space_1) }
            },
        )
        row.addView(copy, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        content.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = context.mnekoPx(R.dimen.mneko_space_4)
        })
    }

    fun section(title: CharSequence, code: CharSequence? = null) {
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.BOTTOM
        }
        row.addView(text(title, R.dimen.mneko_text_section, R.color.mneko_ink, bold = true))
        if (code != null) {
            row.addView(
                text(code, R.dimen.mneko_text_micro, R.color.mneko_muted, mono = true).apply {
                    gravity = Gravity.END
                },
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { gravity = Gravity.END },
            )
        }
        content.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = context.mnekoPx(R.dimen.mneko_space_6)
            bottomMargin = context.mnekoPx(R.dimen.mneko_space_2)
        })
    }

    fun card(accent: Boolean = false, horizontal: Int = R.dimen.mneko_space_4, block: LinearLayout.() -> Unit = {}): LinearLayout =
        LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(if (accent) R.drawable.mneko_bg_card_accent else R.drawable.mneko_bg_card)
            setPadding(context.mnekoPx(horizontal), context.mnekoPx(horizontal), context.mnekoPx(horizontal), context.mnekoPx(horizontal))
            block()
            content.addView(this, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }

    fun entryRow(
        @DrawableRes icon: Int,
        title: CharSequence,
        desc: CharSequence?,
        target: LinearLayout = content,
        onClick: () -> Unit,
    ): View {
        val wrapper = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = context.mnekoPx(R.dimen.mneko_row_min_height)
            setPadding(0, context.mnekoPx(R.dimen.mneko_space_3), 0, context.mnekoPx(R.dimen.mneko_space_3))
            isClickable = true
            isFocusable = true
            background = rippled(context, ColorDrawable(context.mnekoColor(R.color.mneko_transparent)))
            setOnClickListener { onClick() }
            addView(ImageView(context).apply {
                setImageResource(icon)
                setColorFilter(context.mnekoColor(R.color.mneko_muted))
            }, LinearLayout.LayoutParams(context.mnekoPx(R.dimen.mneko_entry_icon), context.mnekoPx(R.dimen.mneko_entry_icon)))
            val copy = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
            copy.addView(text(title, R.dimen.mneko_text_row, R.color.mneko_ink, bold = true))
            if (desc != null) {
                copy.addView(
                    text(desc, R.dimen.mneko_text_small, R.color.mneko_muted).apply {
                        layoutParams = LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                        ).apply { topMargin = context.mnekoPx(R.dimen.mneko_space_1) / 2 }
                    },
                )
            }
            addView(copy, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = context.mnekoPx(R.dimen.mneko_space_3)
            })
            addView(
                ImageView(context).apply {
                    setImageResource(R.drawable.mneko_ic_chevron)
                    setColorFilter(context.mnekoColor(R.color.mneko_muted))
                },
                LinearLayout.LayoutParams(context.mnekoPx(R.dimen.mneko_space_4), context.mnekoPx(R.dimen.mneko_space_4)),
            )
        }
        wrapper.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        wrapper.addView(View(context).apply {
            setBackgroundColor(context.mnekoColor(R.color.mneko_line))
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, context.mnekoPx(R.dimen.mneko_border)))
        target.addView(wrapper, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        return wrapper
    }

    /** 兼容旧描述习惯：以单行说明生成一组入口。 */
    fun entryGroup(vararg rows: View) {
        rows.forEach { content.addView(it) }
    }

    /** 设置项行：只有标题、说明与右侧箭头，不带前置图标。 */
    fun actionRow(
        title: CharSequence,
        desc: CharSequence?,
        enabled: Boolean = true,
        target: LinearLayout = content,
        onClick: () -> Unit,
    ): View {
        val wrapper = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = context.mnekoPx(R.dimen.mneko_touch_min)
            setPadding(0, context.mnekoPx(R.dimen.mneko_space_3), 0, context.mnekoPx(R.dimen.mneko_space_3))
            alpha = if (enabled) 1f else 0.45f
            isClickable = enabled
            isFocusable = enabled
            background = rippled(context, ColorDrawable(context.mnekoColor(R.color.mneko_transparent)))
            setOnClickListener { if (enabled) onClick() }
        }
        row.addView(settingCopy(title, desc), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(
            ImageView(context).apply {
                setImageResource(R.drawable.mneko_ic_chevron)
                setColorFilter(context.mnekoColor(R.color.mneko_muted))
            },
            LinearLayout.LayoutParams(context.mnekoPx(R.dimen.mneko_space_3), context.mnekoPx(R.dimen.mneko_space_3)),
        )
        wrapper.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        target.addView(wrapper, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        return wrapper
    }

    fun toggleRow(
        title: CharSequence,
        desc: CharSequence?,
        checked: Boolean,
        enabled: Boolean = true,
        target: LinearLayout = content,
        onChange: (Boolean) -> Unit,
    ): MnekoSwitchView {
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = context.mnekoPx(R.dimen.mneko_touch_min)
            setPadding(0, context.mnekoPx(R.dimen.mneko_space_3), 0, context.mnekoPx(R.dimen.mneko_space_3))
        }
        val copy = settingCopy(title, desc)
        row.addView(copy, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val switch = MnekoSwitchView(context).apply {
            isChecked = checked
            isEnabled = enabled
            alpha = if (enabled) 1f else DISABLED_ALPHA
            setOnCheckedChangeListener(onChange)
        }
        row.addView(switch, LinearLayout.LayoutParams(context.mnekoPx(R.dimen.mneko_switch_width), context.mnekoPx(R.dimen.mneko_switch_height)).apply {
            marginStart = context.mnekoPx(R.dimen.mneko_space_3)
        })
        target.addView(row)
        return switch
    }

    fun rangeRow(
        title: CharSequence,
        desc: CharSequence?,
        value: Int,
        min: Int,
        max: Int,
        step: Int,
        unit: CharSequence,
        enabled: Boolean = true,
        target: LinearLayout = content,
        onChange: (Int) -> Unit,
    ): SeekBar {
        val block = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, context.mnekoPx(R.dimen.mneko_space_3), 0, context.mnekoPx(R.dimen.mneko_space_3))
            alpha = if (enabled) 1f else DISABLED_ALPHA
        }
        val heading = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.TOP
        }
        heading.addView(settingCopy(title, desc), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val output = text("$value$unit", R.dimen.mneko_text_small, R.color.mneko_accent, mono = true)
        heading.addView(output)
        block.addView(heading)
        val bar = SeekBar(context).apply {
            this.max = (max - min) / step
            progress = (value - min) / step
            isEnabled = enabled
            progressTintList = ColorStateList.valueOf(context.mnekoColor(R.color.mneko_accent))
            thumbTintList = ColorStateList.valueOf(context.mnekoColor(R.color.mneko_accent))
            setOnSeekBarChangeListener(
                object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                        val v = min + progress * step
                        output.text = "$v$unit"
                        if (fromUser) onChange(v)
                    }

                    override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit

                    override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
                },
            )
        }
        block.addView(bar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = context.mnekoPx(R.dimen.mneko_space_2)
        })
        target.addView(block)
        return bar
    }

    fun selectRow(
        title: CharSequence,
        desc: CharSequence?,
        options: List<Pair<String, CharSequence>>,
        selected: String,
        enabled: Boolean = true,
        target: LinearLayout = content,
        onSelected: (String) -> Unit,
    ) {
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = context.mnekoPx(R.dimen.mneko_touch_min)
            setPadding(0, context.mnekoPx(R.dimen.mneko_space_3), 0, context.mnekoPx(R.dimen.mneko_space_3))
            alpha = if (enabled) 1f else DISABLED_ALPHA
            isClickable = enabled
            isFocusable = enabled
            background = rippled(context, ColorDrawable(context.mnekoColor(R.color.mneko_transparent)))
        }
        row.addView(settingCopy(title, desc), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val current = options.firstOrNull { it.first == selected } ?: options.firstOrNull()
        val value = text(current?.second ?: "", R.dimen.mneko_text_small, R.color.mneko_accent)
        row.addView(value)
        row.addView(ImageView(context).apply {
            setImageResource(R.drawable.mneko_ic_chevron)
            setColorFilter(context.mnekoColor(R.color.mneko_accent))
        }, LinearLayout.LayoutParams(context.mnekoPx(R.dimen.mneko_space_3), context.mnekoPx(R.dimen.mneko_space_3)).apply {
            marginStart = context.mnekoPx(R.dimen.mneko_space_1)
        })
        row.setOnClickListener {
            if (!enabled) return@setOnClickListener
            val labels = options.map { it.second.toString() }.toTypedArray()
            val index = options.indexOfFirst { it.first == selected }.coerceAtLeast(0)
            AlertDialog
                .Builder(context)
                .setTitle(title)
                .setSingleChoiceItems(labels, index) { dialog, which ->
                    dialog.dismiss()
                    val key = options[which].first
                    value.text = options[which].second
                    onSelected(key)
                }.setNegativeButton(android.R.string.cancel, null)
                .show()
        }
        target.addView(row)
    }

    fun segmented(
        title: CharSequence?,
        code: CharSequence?,
        options: List<Pair<String, CharSequence>>,
        selected: String,
        onSelected: (String) -> Unit,
    ) {
        if (title != null) section(title, code)
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundResource(R.drawable.mneko_bg_input)
            setPadding(context.mnekoPx(R.dimen.mneko_border), context.mnekoPx(R.dimen.mneko_border), context.mnekoPx(R.dimen.mneko_border), context.mnekoPx(R.dimen.mneko_border))
        }
        options.forEach { (key, label) ->
            val active = key == selected
            val button = TextView(context).apply {
                text = label
                gravity = Gravity.CENTER
                setTextSize(TypedValue.COMPLEX_UNIT_PX, context.mnekoSp(R.dimen.mneko_text_small))
                setTextColor(context.mnekoColor(if (active) R.color.mneko_on_accent else R.color.mneko_ink))
                typeface = context.mnekoTypeface(bold = active)
                minimumHeight = context.mnekoPx(R.dimen.mneko_touch_min)
                gravity = Gravity.CENTER
                if (active) setBackgroundColor(context.mnekoColor(R.color.mneko_accent))
                isClickable = true
                setOnClickListener { onSelected(key) }
            }
            row.addView(button, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                height = context.mnekoPx(R.dimen.mneko_touch_min)
            })
        }
        content.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = context.mnekoPx(R.dimen.mneko_space_2)
        })
    }

    fun statusPanel(vararg lines: Pair<CharSequence, CharSequence>) {
        card { lines.forEach { (label, value) -> addView(statusLine(label, value)) } }
    }

    fun statusLine(label: CharSequence, value: CharSequence): View {
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, context.mnekoPx(R.dimen.mneko_space_2), 0, context.mnekoPx(R.dimen.mneko_space_2))
        }
        row.addView(text(label, R.dimen.mneko_text_small, R.color.mneko_muted), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(text(value, R.dimen.mneko_text_small, R.color.mneko_ink, mono = true))
        return row
    }

    fun previewPanel(
        label: CharSequence,
        body: CharSequence,
        meta: CharSequence? = null,
        target: LinearLayout = content,
    ) {
        val panel = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.mneko_bg_preview)
            setPadding(context.mnekoPx(R.dimen.mneko_space_4), context.mnekoPx(R.dimen.mneko_space_4), context.mnekoPx(R.dimen.mneko_space_4), context.mnekoPx(R.dimen.mneko_space_4))
        }
        panel.addView(text(label, R.dimen.mneko_text_micro, R.color.mneko_muted, mono = true, letterSpacing = 0.12f))
        panel.addView(
            text(body, R.dimen.mneko_text_body, R.color.mneko_ink).apply {
                setLineSpacing(context.mnekoSp(R.dimen.mneko_space_1), 1f)
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                ).apply { topMargin = context.mnekoPx(R.dimen.mneko_space_3) }
            },
        )
        if (meta != null) {
            panel.addView(
                text(meta, R.dimen.mneko_text_micro, R.color.mneko_muted).apply {
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                    ).apply { topMargin = context.mnekoPx(R.dimen.mneko_space_2) }
                },
            )
        }
        content.addView(panel, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = context.mnekoPx(R.dimen.mneko_space_3)
        })
    }

    fun previewPanelIn(
        target: LinearLayout,
        label: CharSequence,
        body: CharSequence,
        meta: CharSequence? = null,
    ) {
        val panel = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.mneko_bg_preview)
            setPadding(context.mnekoPx(R.dimen.mneko_space_4), context.mnekoPx(R.dimen.mneko_space_4), context.mnekoPx(R.dimen.mneko_space_4), context.mnekoPx(R.dimen.mneko_space_4))
        }
        panel.addView(text(label, R.dimen.mneko_text_micro, R.color.mneko_muted, mono = true, letterSpacing = 0.12f))
        panel.addView(
            text(body, R.dimen.mneko_text_body, R.color.mneko_ink).apply {
                setLineSpacing(context.mnekoSp(R.dimen.mneko_space_1), 1f)
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                ).apply { topMargin = context.mnekoPx(R.dimen.mneko_space_3) }
            },
        )
        if (meta != null) {
            panel.addView(
                text(meta, R.dimen.mneko_text_micro, R.color.mneko_muted).apply {
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                    ).apply { topMargin = context.mnekoPx(R.dimen.mneko_space_2) }
                },
            )
        }
        target.addView(panel, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = context.mnekoPx(R.dimen.mneko_space_3)
        })
    }

    fun quickAction(
        @DrawableRes icon: Int,
        title: CharSequence,
        desc: CharSequence?,
        onClick: () -> Unit,
    ): View {
        val button = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.mneko_bg_button_secondary)
            setPadding(context.mnekoPx(R.dimen.mneko_space_3), context.mnekoPx(R.dimen.mneko_space_3), context.mnekoPx(R.dimen.mneko_space_3), context.mnekoPx(R.dimen.mneko_space_3))
            minimumHeight = context.mnekoPx(R.dimen.mneko_space_7) * 2
            isClickable = true
            isFocusable = true
            setOnClickListener { onClick() }
        }
        button.addView(ImageView(context).apply {
            setImageResource(icon)
            setColorFilter(context.mnekoColor(R.color.mneko_accent))
        }, LinearLayout.LayoutParams(context.mnekoPx(R.dimen.mneko_nav_icon), context.mnekoPx(R.dimen.mneko_nav_icon)))
        button.addView(
            text(title, R.dimen.mneko_text_small, R.color.mneko_ink).apply {
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                ).apply { topMargin = context.mnekoPx(R.dimen.mneko_space_2) }
            },
        )
        if (desc != null) {
            button.addView(
                text(desc, R.dimen.mneko_text_micro, R.color.mneko_muted).apply {
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                    ).apply { topMargin = context.mnekoPx(R.dimen.mneko_space_1) / 2 }
                },
            )
        }
        return button
    }

    fun quickActionGrid(vararg actions: View) {
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        actions.forEach { action ->
            row.addView(action, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = context.mnekoPx(R.dimen.mneko_space_2)
            })
        }
        content.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = context.mnekoPx(R.dimen.mneko_space_2)
        })
    }

    fun primaryButton(title: CharSequence, onClick: () -> Unit): TextView = button(title, primary = true, onClick = onClick).also { content.addView(it, fullWidthButtonParams()) }

    fun secondaryButton(title: CharSequence, onClick: () -> Unit): TextView = button(title, primary = false, onClick = onClick).also { content.addView(it, fullWidthButtonParams()) }

    fun buttonRow(primaryTitle: CharSequence, onPrimary: () -> Unit, secondaryTitle: CharSequence, onSecondary: () -> Unit) {
        val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        row.addView(button(secondaryTitle, primary = false, onClick = onSecondary), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginEnd = context.mnekoPx(R.dimen.mneko_space_2)
        })
        row.addView(button(primaryTitle, primary = true, onClick = onPrimary), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginStart = context.mnekoPx(R.dimen.mneko_space_2)
        })
        content.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = context.mnekoPx(R.dimen.mneko_space_3)
        })
    }

    private fun button(title: CharSequence, primary: Boolean, onClick: () -> Unit): TextView =
        TextView(context).apply {
            text = title
            gravity = Gravity.CENTER
            minimumHeight = context.mnekoPx(R.dimen.mneko_button_height)
            setTextSize(TypedValue.COMPLEX_UNIT_PX, context.mnekoSp(R.dimen.mneko_text_row))
            setTextColor(context.mnekoColor(if (primary) R.color.mneko_on_accent else R.color.mneko_ink))
            typeface = context.mnekoTypeface(bold = primary)
            setBackgroundResource(if (primary) R.drawable.mneko_bg_button_primary else R.drawable.mneko_bg_button_secondary)
            isClickable = true
            isFocusable = true
            setOnClickListener { onClick() }
        }

    private fun fullWidthButtonParams() = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
        topMargin = context.mnekoPx(R.dimen.mneko_space_3)
    }

    fun footnote(left: CharSequence, right: CharSequence) {
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        row.addView(text(left, R.dimen.mneko_text_micro, R.color.mneko_muted, mono = true, letterSpacing = 0.12f), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(text(right, R.dimen.mneko_text_micro, R.color.mneko_muted, mono = true, letterSpacing = 0.05f))
        content.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = context.mnekoPx(R.dimen.mneko_space_7)
        })
    }

    fun tags(vararg tags: CharSequence) {
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        tags.forEach { tag ->
            val label = text(tag, R.dimen.mneko_text_micro, R.color.mneko_muted).apply {
                setBackgroundResource(R.drawable.mneko_bg_tag)
                setPadding(context.mnekoPx(R.dimen.mneko_space_2), context.mnekoPx(R.dimen.mneko_space_1) / 2, context.mnekoPx(R.dimen.mneko_space_2), context.mnekoPx(R.dimen.mneko_space_1) / 2)
            }
            row.addView(label, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                marginEnd = context.mnekoPx(R.dimen.mneko_space_1)
            })
        }
        content.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = context.mnekoPx(R.dimen.mneko_space_2)
        })
    }

    fun inputField(
        hint: CharSequence,
        value: CharSequence = "",
        multiline: Boolean = false,
        onChange: ((String) -> Unit)? = null,
    ): EditText = EditText(context).apply {
        this.hint = hint
        setText(value)
        setTextSize(TypedValue.COMPLEX_UNIT_PX, context.mnekoSp(R.dimen.mneko_text_body))
        setTextColor(context.mnekoColor(R.color.mneko_ink))
        setHintTextColor(context.mnekoColor(R.color.mneko_muted))
        setBackgroundResource(R.drawable.mneko_bg_input)
        setPadding(
            context.mnekoPx(R.dimen.mneko_space_3),
            context.mnekoPx(R.dimen.mneko_space_2),
            context.mnekoPx(R.dimen.mneko_space_3),
            context.mnekoPx(R.dimen.mneko_space_2),
        )
        inputType = if (multiline) {
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
        } else {
            InputType.TYPE_CLASS_TEXT
        }
        if (multiline) {
            minLines = 3
            gravity = Gravity.TOP or Gravity.START
        }
        if (onChange != null) {
            addTextChangedListener(
                object : android.text.TextWatcher {
                    override fun afterTextChanged(s: android.text.Editable?) = onChange(s?.toString().orEmpty())
                    override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                    override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
                },
            )
        }
    }

    fun add(view: View) {
        content.addView(view, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    }

    /** 重新渲染时清空旧内容，滚动位置由调用方保存。 */
    fun reset() {
        content.removeAllViews()
    }

    fun hairline(): View = View(context).apply {
        setBackgroundColor(context.mnekoColor(R.color.mneko_line))
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, context.mnekoPx(R.dimen.mneko_border))
    }

    private fun settingCopy(title: CharSequence, desc: CharSequence?): LinearLayout =
        LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            addView(text(title, R.dimen.mneko_text_row, R.color.mneko_ink))
            if (desc != null) {
                addView(
                    text(desc, R.dimen.mneko_text_small, R.color.mneko_muted).apply {
                        layoutParams = LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                        ).apply { topMargin = context.mnekoPx(R.dimen.mneko_space_1) / 2 }
                    },
                )
            }
        }

    private companion object {
        const val DISABLED_ALPHA = 0.45f
    }
}
