/*
 * SPDX-FileCopyrightText: 2025 Mneko contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.osfans.trime.mneko.emotion

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.security.MessageDigest
import java.text.Normalizer
import java.util.Locale
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.sqrt

/**
 * 内置字符 n-gram 情绪模型（完全离线、纯 JVM）。
 *
 * 与训练脚本 `materials/emotion_model/train.py` 的推理完全一致：
 * 字符 2-3 gram → 次线性 TF × IDF → L2 归一化 → 线性打分 → 温度缩放 → softmax。
 * 模型文件缺失、校验失败或格式异常时由调用方静默回退规则引擎。
 */
class EmotionModel private constructor(
    /** 模型实际输出的细情绪集合，界面据此如实标注“模型能判哪几类”。 */
    val labels: List<Mood>,
    private val minN: Int,
    private val maxN: Int,
    private val temperature: Double,
    private val bias: DoubleArray,
    private val grams: Map<String, Int>,
    private val idf: DoubleArray,
    private val weights: Array<DoubleArray>,
) {
    data class Prediction(
        val mood: Mood,
        val confidence: Double,
        val margin: Double,
    )

    fun predict(sentence: String): Prediction? {
        val text = normalize(sentence)
        if (text.length < minN) return null

        val counts = HashMap<Int, Int>()
        for (n in minN..maxN) {
            if (text.length < n) break
            for (i in 0..text.length - n) {
                val index = grams[text.substring(i, i + n)] ?: continue
                counts[index] = (counts[index] ?: 0) + 1
            }
        }
        if (counts.isEmpty()) return null

        var normSq = 0.0
        for ((index, count) in counts) {
            val value = tf(count) * idf[index]
            normSq += value * value
        }
        val norm = sqrt(normSq)
        if (norm <= 0.0) return null

        val logits = DoubleArray(labels.size) { bias[it] }
        for ((index, count) in counts) {
            val value = tf(count) * idf[index] / norm
            for (label in labels.indices) {
                logits[label] += weights[label][index] * value
            }
        }

        var top = 0
        var second = -1
        for (index in 1 until logits.size) {
            if (logits[index] > logits[top]) {
                second = top
                top = index
            } else if (second < 0 || logits[index] > logits[second]) {
                second = index
            }
        }
        val probabilities = softmax(logits)
        val confidence = probabilities[top]
        val margin =
            if (second >= 0) {
                confidence - probabilities[second]
            } else {
                confidence
            }
        return Prediction(labels[top], confidence, margin)
    }

    private fun tf(count: Int): Double = 1.0 + ln(count.toDouble())

    private fun softmax(logits: DoubleArray): DoubleArray {
        var max = logits[0]
        for (value in logits) if (value > max) max = value
        var sum = 0.0
        val result = DoubleArray(logits.size)
        for (index in logits.indices) {
            val value = exp((logits[index] - max) / temperature)
            result[index] = value
            sum += value
        }
        if (sum <= 0.0) return DoubleArray(logits.size)
        for (index in result.indices) result[index] /= sum
        return result
    }

    companion object {
        private val json =
            Json {
                ignoreUnknownKeys = true
                isLenient = false
            }

        /**
         * @param bytes 模型 JSON 字节；调用方负责先校验 sha256
         * @return 解析失败或格式不合法时返回 null，绝不抛异常
         */
        fun load(bytes: ByteArray): EmotionModel? =
            try {
                val file = json.decodeFromString(ModelFile.serializer(), bytes.toString(Charsets.UTF_8))
                build(file)
            } catch (_: Throwable) {
                null
            }

        fun sha256(bytes: ByteArray): String =
            MessageDigest
                .getInstance("SHA-256")
                .digest(bytes)
                .joinToString("") { "%02x".format(it) }

        /** 与训练脚本一致：NFC + 小写 + 只保留字母与数字。 */
        fun normalize(text: String): String {
            val normalized = Normalizer.normalize(text, Normalizer.Form.NFC).lowercase(Locale.ROOT)
            val builder = StringBuilder(normalized.length)
            for (ch in normalized) {
                if (ch.isLetterOrDigit()) builder.append(ch)
            }
            return builder.toString()
        }

        private fun build(file: ModelFile): EmotionModel? {
            if (file.schema != 1) return null
            if (file.minN < 1 || file.maxN < file.minN) return null
            if (file.temperature <= 0.0) return null
            if (file.labels.isEmpty()) return null
            if (file.bias.size != file.labels.size) return null
            if (file.grams.size != file.idf.size) return null
            if (file.weights.size != file.labels.size) return null
            if (file.weights.any { it.size != file.grams.size }) return null
            if (file.grams.size != file.grams.toSet().size) return null

            val moods = ArrayList<Mood>(file.labels.size)
            for (name in file.labels) {
                val mood = Mood.fromConfig(name) ?: return null
                if (moods.contains(mood)) return null
                moods.add(mood)
            }

            val index = HashMap<String, Int>(file.grams.size * 2)
            for (i in file.grams.indices) index[file.grams[i]] = i

            return EmotionModel(
                labels = moods,
                minN = file.minN,
                maxN = file.maxN,
                temperature = file.temperature,
                bias = file.bias.toDoubleArray(),
                grams = index,
                idf = file.idf.toDoubleArray(),
                weights = Array(file.weights.size) { file.weights[it].toDoubleArray() },
            )
        }
    }

    @Serializable
    private data class ModelFile(
        val schema: Int = 0,
        val labels: List<String> = emptyList(),
        @SerialName("min_n") val minN: Int = 0,
        @SerialName("max_n") val maxN: Int = 0,
        val temperature: Double = 0.0,
        val bias: List<Double> = emptyList(),
        val grams: List<String> = emptyList(),
        val idf: List<Double> = emptyList(),
        val weights: List<List<Double>> = emptyList(),
    )
}
