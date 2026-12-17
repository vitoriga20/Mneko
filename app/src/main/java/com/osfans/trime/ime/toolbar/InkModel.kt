// SPDX-License-Identifier: GPL-3.0-or-later
package com.osfans.trime.ime.toolbar

import com.osfans.trime.mneko.keyboard.ShapeNetwork
import android.content.res.AssetManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlin.math.max

internal class InkModel private constructor(private val assets: AssetManager) {
    companion object {
        @Volatile private var cached: InkModel? = null

        fun get(assets: AssetManager) = cached ?: synchronized(this) {
            cached ?: InkModel(assets).also { cached = it }
        }
    }

    private fun table(name: String) =
        assets.open("mneko/keyboard/$name.tsv").bufferedReader().useLines { lines ->
            lines.associate { it.substringBefore('\t') to it.substringAfter('\t') }
        }

    private val strokes = table("strokes")
    private val readings = table("readings")
    private val network by lazy { assets.open("mneko/keyboard/shapes.bin").use { ShapeNetwork(it) } }

    suspend fun recognize(input: List<InkStroke>): List<Pair<String, String>> {
        val key = input.joinToString("") { it.code.toString() }
        val exact = strokes[key].orEmpty().filter { !it.isSurrogate() }
        val alternatives = strokes.asSequence().filter { it.key.startsWith(key) && it.key != key }
            .take(20).joinToString("") { it.value }.filter { !it.isSurrogate() }
        val candidates = linkedSetOf<Char>()
        currentCoroutineContext().ensureActive()
        if (input.isNotEmpty() && input.all { it.points.isNotEmpty() }) {
            val normal = network.predict(raster(input, .83f, 2.15f))
            currentCoroutineContext().ensureActive()
            val thin = network.predict(raster(input, .65f, 1.5f))
            val scores = normal.indices.associate { network.alphabet[it] to normal[it] * .6f + thin[it] * .4f }
            val ranks = scores.keys.sortedByDescending { scores[it] }
            val boosted = ranks.take(60).sortedByDescending { scores.getValue(it) + if (it in exact) 3.3f else 0f }
            candidates.add(boosted.first())
            candidates.add(ranks.first())
            exact.firstOrNull()?.let { candidates.add(it) }
            candidates.addAll(boosted.take(5))
        }
        candidates.addAll(exact.toList())
        candidates.addAll(alternatives.toList())
        return candidates.take(36).map { it.toString() to readings[it.toString()].orEmpty() }
    }

    private fun raster(input: List<InkStroke>, ratio: Float, thickness: Float): FloatArray {
        val points = input.flatMap { it.points }
        val left = points.minOf { it.x }
        val top = points.minOf { it.y }
        val w = points.maxOf { it.x } - left
        val h = points.maxOf { it.y } - top
        val floor = max(1f, max(w, h) * ratio)
        val sx = 24.5f / max(w, floor)
        val sy = 24.5f / max(h, floor)
        val bitmap = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val brush = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = Color.WHITE
            strokeJoin = Paint.Join.ROUND
            strokeCap = Paint.Cap.ROUND
            strokeWidth = thickness
        }
        val path = Path()
        for (stroke in input) {
            path.rewind()
            stroke.points.forEachIndexed { index, p ->
                val x = 16 + (p.x - left - w / 2) * sx
                val y = 16 + (p.y - top - h / 2) * sy
                if (index == 0) {
                    path.moveTo(x, y)
                    path.rLineTo(.01f, .01f)
                } else path.lineTo(x, y)
            }
            canvas.drawPath(path, brush)
        }
        val pixels = IntArray(1024)
        bitmap.getPixels(pixels, 0, 32, 0, 0, 32, 32)
        bitmap.recycle()
        return FloatArray(1024) { (pixels[it] ushr 24) / 255f }
    }
}
