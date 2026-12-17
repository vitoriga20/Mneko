// SPDX-License-Identifier: GPL-3.0-or-later
package com.osfans.trime.mneko.keyboard

import java.io.DataInputStream
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** 32 x 32 grayscale input, 3 convolution/pooling blocks, 2 dense layers.
 * Weights are stored as signed bytes with one float scale per output.
 */
internal class ShapeNetwork(stream: InputStream) {
    private class Layer(val weights: FloatArray, val bias: FloatArray)
    private val layers: List<Layer>
    val alphabet: String

    init {
        val data = DataInputStream(stream.buffered())
        fun block(): ByteArray = ByteArray(data.readInt().also { require(it in 1..1000000) }).also { data.readFully(it) }
        fun floats(): FloatArray {
            val buf = ByteBuffer.wrap(block()).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer()
            return FloatArray(buf.remaining()).also { buf.get(it) }
        }
        alphabet = block().toString(Charsets.UTF_8)
        layers = List(5) {
            val raw = block()
            val scales = floats()
            val bias = floats()
            val stride = raw.size / bias.size
            require(stride * bias.size == raw.size && bias.size == scales.size)
            Layer(FloatArray(raw.size) { i -> raw[i] * scales[i / stride] }, bias)
        }
        require(layers.last().bias.size == alphabet.length)
    }

    fun predict(pixels: FloatArray): FloatArray {
        require(pixels.size == 1024)
        var input = pixels
        for (i in 0..2) input = features(input, 32 shr i, layers[i])
        for (i in 3..4) {
            val layer = layers[i]
            val next = layer.bias.copyOf()
            for (row in next.indices) {
                var sum = next[row]
                val start = row * input.size
                for (j in input.indices) sum += input[j] * layer.weights[start + j]
                next[row] = if (i == 3) maxOf(0f, sum) else sum
            }
            input = next
        }
        return input
    }

    private fun features(input: FloatArray, n: Int, layer: Layer): FloatArray {
        val channels = input.size / (n * n)
        val pitch = n + 2
        val plane = pitch * pitch
        val padded = FloatArray(channels * plane)
        for (c in 0 until channels) for (y in 0 until n) {
            val start = (c * n + y) * n
            input.copyInto(padded, c * plane + (y + 1) * pitch + 1, start, start + n)
        }
        val out = FloatArray(n * n * layer.bias.size / 4)
        val block = FloatArray(n * n)
        var pos = 0
        val w = layer.weights
        for (f in layer.bias.indices) {
            block.fill(layer.bias[f])
            for (c in 0 until channels) {
                val a = (f * channels + c) * 9
                for (y in 0 until n) {
                    var k = c * plane + y * pitch
                    for (x in 0 until n) {
                        block[y * n + x] +=
                            padded[k] * w[a] + padded[k + 1] * w[a + 1] + padded[k + 2] * w[a + 2] +
                            padded[k + pitch] * w[a + 3] + padded[k + pitch + 1] * w[a + 4] + padded[k + pitch + 2] * w[a + 5] +
                            padded[k + pitch * 2] * w[a + 6] + padded[k + pitch * 2 + 1] * w[a + 7] + padded[k + pitch * 2 + 2] * w[a + 8]
                        k++
                    }
                }
            }
            for (y in 0 until n step 2) for (x in 0 until n step 2) {
                val j = y * n + x
                out[pos++] = maxOf(0f, maxOf(block[j], block[j + 1]), maxOf(block[j + n], block[j + n + 1]))
            }
        }
        return out
    }
}
