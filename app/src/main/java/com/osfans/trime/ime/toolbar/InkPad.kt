// SPDX-License-Identifier: GPL-3.0-or-later
package com.osfans.trime.ime.toolbar

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
import android.view.MotionEvent
import android.view.View
import splitties.dimensions.dp
import kotlin.math.abs
import kotlin.math.hypot

internal data class InkStroke(val code: Char, val points: List<PointF>)

internal class InkPad(context: Context, color: Int, private val changed: (List<InkStroke>) -> Unit) : View(context) {
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        strokeWidth = context.dp(3).toFloat()
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        style = Paint.Style.STROKE
    }
    private val guide = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        alpha = 60
        textSize = context.dp(17).toFloat()
        textAlign = Paint.Align.CENTER
    }
    private val strokes = mutableListOf<InkStroke>()
    private val current = mutableListOf<PointF>()
    private val path = Path()
    private fun update() {
        invalidate()
        changed(strokes.toList())
    }
    fun undo() {
        if (strokes.isNotEmpty()) strokes.removeAt(strokes.lastIndex)
        update()
    }
    fun clear() {
        strokes.clear()
        current.clear()
        update()
    }
    fun key(code: Char) {
        if (strokes.size < 40) strokes.add(InkStroke(code, emptyList()))
        update()
    }
    private fun classify(): Char {
        val first = current.first()
        val dx = current.last().x - first.x
        val dy = current.last().y - first.y
        val d = hypot(dx, dy)
        if (d < context.dp(3) && current.size <= 3) return 'n'
        var len = 0f
        var bend = 0f
        var prev = first
        current.forEach {
            len += hypot(it.x - prev.x, it.y - prev.y)
            bend = maxOf(bend, abs(dy * (it.x - first.x) - dx * (it.y - first.y)) / maxOf(1f, d))
            prev = it
        }
        return when {
            len > context.dp(8) && (len > 1.3f * d || bend > maxOf(context.dp(4).toFloat(), d * .28f)) -> 'z'
            abs(dy) < abs(dx) * .43f -> 'h'
            abs(dx) < abs(dy) * .27f -> 's'
            dx < 0 -> 'p'
            else -> 'n'
        }
    }
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (strokes.size >= 40) return false
                current.clear()
                current.add(PointF(event.x, event.y))
                parent.requestDisallowInterceptTouchEvent(true)
            }
            MotionEvent.ACTION_MOVE -> if (current.size < 1024) current.add(PointF(event.x, event.y))
            MotionEvent.ACTION_UP -> {
                current.add(PointF(event.x, event.y))
                strokes.add(InkStroke(classify(), current.toList()))
                current.clear()
                update()
                performClick()
            }
            MotionEvent.ACTION_CANCEL -> current.clear()
        }
        invalidate()
        return true
    }
    override fun performClick(): Boolean = super.performClick()
    override fun onDraw(canvas: Canvas) {
        canvas.drawLine(width / 2f, 0f, width / 2f, height.toFloat(), guide)
        canvas.drawLine(0f, height / 2f, width.toFloat(), height / 2f, guide)
        fun draw(points: List<PointF>) {
            val p = points.firstOrNull() ?: return
            path.rewind()
            path.moveTo(p.x, p.y)
            path.rLineTo(.01f, .01f)
            for (v in points) path.lineTo(v.x, v.y)
            canvas.drawPath(path, ink)
        }
        strokes.forEach { draw(it.points) }
        draw(current)
        if (strokes.isEmpty() && current.isEmpty()) {
            canvas.drawText("写一个字", width / 2f, height / 2f + guide.textSize / 3, guide)
        } else if (strokes.any { it.points.isEmpty() }) {
            val text = strokes.takeLast(8).joinToString("") { "一丨丿丶乙"["hspnz".indexOf(it.code)].toString() }
            canvas.drawText(text, width / 2f, height - 10f, inkText)
        }
    }
    private val inkText = Paint(guide).apply { alpha = 255 }
}
