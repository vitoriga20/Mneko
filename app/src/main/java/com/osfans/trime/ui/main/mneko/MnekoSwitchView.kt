/*
 * SPDX-FileCopyrightText: 2025 Mneko contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.osfans.trime.ui.main.mneko

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import com.osfans.trime.R

/**
 * 纸感开关：细长胶囊 + 圆形滑块，开时填充强调色，关时用分隔线色。
 */
class MnekoSwitchView
@JvmOverloads
constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    var isChecked: Boolean = false
        set(value) {
            if (field == value) return
            field = value
            invalidate()
            listener?.invoke(value)
        }

    private var listener: ((Boolean) -> Unit)? = null

    fun setOnCheckedChangeListener(block: (Boolean) -> Unit) {
        listener = block
    }

    init {
        isClickable = true
        isFocusable = true
        setOnClickListener { if (isEnabled) isChecked = !isChecked }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val radius = h / 2f
        paint.style = Paint.Style.FILL
        paint.color = context.mnekoColor(if (isChecked) R.color.mneko_accent else R.color.mneko_line)
        canvas.drawRoundRect(RectF(0f, 0f, w, h), radius, radius, paint)
        val knob = h - 2f * paddingForKnob()
        val left = if (isChecked) w - knob - paddingForKnob() else paddingForKnob()
        paint.color = context.mnekoColor(R.color.mneko_card)
        canvas.drawOval(RectF(left, paddingForKnob(), left + knob, paddingForKnob() + knob), paint)
    }

    private fun paddingForKnob(): Float =
        if (height > 0) height * KNOB_PADDING_RATIO else 0f

    override fun setEnabled(enabled: Boolean) {
        super.setEnabled(enabled)
        alpha = if (enabled) 1f else 0.45f
    }

    private companion object {
        const val KNOB_PADDING_RATIO = 0.14f
    }
}
