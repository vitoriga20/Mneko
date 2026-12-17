// SPDX-License-Identifier: GPL-3.0-or-later
package com.osfans.trime.ime.toolbar

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Shader
import android.graphics.Paint
import android.graphics.Path
import android.os.SystemClock
import android.view.View
import com.osfans.trime.R
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** Animate only this button. Audio callbacks supply amplitude, never the PCM samples. */
internal class VoiceButton(context: Context, color: Int, accent: Int) : View(context) {
    private val mic = requireNotNull(context.getDrawable(R.drawable.mneko_tool_mic)).mutate().apply { setTint(color) }
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        this.color = accent
    }
    private val gradient = LinearGradient(
        -14f, -10f, 14f, 10f,
        if (android.graphics.Color.red(color) > 160) intArrayOf(0xff5fada9.toInt(), 0xffa0e0d8.toInt(), 0xff439794.toInt())
        else intArrayOf(0xff103e40.toInt(), 0xff20635f.toInt(), 0xff0b373b.toInt()),
        null, Shader.TileMode.CLAMP,
    )
    private val line = Path()
    private var phase = 0.0
    private var live = false
    private var target = 0f
    private var volume = 0f
    private var progress = 0f
    private var last = 0L
    fun update(active: Boolean, level: Float) {
        live = active
        target = if (active) level else 0f
        contentDescription = if (active) "结束语音输入" else "语音输入"
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val now = SystemClock.uptimeMillis()
        val dt = (now - last).coerceIn(1, 40)
        last = now
        progress = (progress + (if (live) dt / 820f else -dt / 520f)).coerceIn(0f, 1f)
        volume += (target - volume) * (1f - exp(-dt / if (target > volume) 70f else 235f))
        phase += dt * (.85 + volume * 1.48) / 1000
        fun ease(start: Float, end: Float): Float {
            val f = ((progress - start) / (end - start)).coerceIn(0f, 1f)
            return f * f * (3 - 2 * f)
        }
        val unit = min(resources.displayMetrics.density, min(width, height) / 38f)
        canvas.translate(width / 2f, height / 2f)
        canvas.scale(unit, unit)
        if (progress == 0f && !live) {
            mic.setBounds(-12, -12, 12, 12)
            mic.draw(canvas)
            return
        }
        val open = ease(.03f, .76f)
        val fan = ease(.21f, 1f)
        val foot = 1 - ease(0f, .37f)
        stroke.strokeCap = Paint.Cap.ROUND
        if (foot > 0) {
            stroke.shader = null
            stroke.alpha = (255 * foot).toInt()
            stroke.strokeWidth = 1.8f
            canvas.save()
            canvas.translate(0f, -2.5f * (1 - foot))
            canvas.scale(1f, .3f + .7f * foot)
            canvas.drawArc(-7f, -8f, 7f, 6f, 0f, 180f, false, stroke)
            canvas.drawLine(0f, 6f, 0f, 9f, stroke)
            canvas.drawLine(-3f * foot, 9f, 3f * foot, 9f, stroke)
            canvas.restore()
        }
        val radius = 3 + open * (10.5f + volume * 3.5f)
        val stem = (1 - open) * 3
        canvas.translate(0f, -stem)
        canvas.rotate(fan * (-30 + 14 * sin(phase) + 6 * cos(phase * 1.67)).toFloat())
        stroke.shader = gradient
        stroke.strokeWidth = 1.8f - .9f * fan
        stroke.alpha = (250 - 70 * fan).toInt()
        line.rewind()
        line.addRoundRect(-radius, -radius - stem, radius, radius + stem, radius, radius, Path.Direction.CW)
        canvas.drawPath(line, stroke)
        if (fan > 0) {
            canvas.clipPath(line)
            val tilt = .24 + .18 * sin(phase * 1.26) + .075 * sin(phase * 2.14)
            for (side in -1..1 step 2) {
                stroke.strokeWidth = if (side < 0) .68f else .98f + volume * .19f
                stroke.alpha = ((if (side < 0) 68 else 228) * fan).toInt()
                for (n in -5..5) {
                    val lat = n * .248 * fan
                    val y0 = sin(lat) * sqrt(1 - tilt * tilt)
                    val rx = cos(lat)
                    line.rewind()
                    for (i in 0..42) {
                        val angle = PI * i / 42
                        val x = rx * cos(angle)
                        val z = rx * sin(angle) * side
                        val wave = (.075 + .14 * volume) * sin(3.6 * x - 2.5 * phase + lat * 2.2)
                        val y = y0 + z * (tilt + wave)
                        val twist = (.32 + .13 * sin(phase * 1.15)) * x * fan
                        val px = (radius * (x * cos(twist) - y * sin(twist))).toFloat()
                        val py = (radius * (x * sin(twist) + y * cos(twist))).toFloat()
                        if (i == 0) line.moveTo(px, py) else line.lineTo(px, py)
                    }
                    canvas.drawPath(line, stroke)
                }
            }
        }
        postInvalidateOnAnimation()
    }
}
