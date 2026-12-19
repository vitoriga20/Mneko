/*
 * SPDX-FileCopyrightText: 2025 Mneko contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.osfans.trime.mneko.emotion

import com.osfans.trime.mneko.EmotionConfig
import kotlin.math.exp
import kotlin.math.min

/**
 * 完全离线的规则情绪引擎。所有权重与词表来自配置，本类不内联任何阈值。
 * 判定顺序与提示词 §4.2 一致，所有特征可单测。
 *
 * 内部按 12 类 [Mood] 累加，再聚合到 [Emotion] 粗类计算阈值；
 * 这样旧配置（只有 8 类）行为不变，新增细类只影响颜文字选取。
 */
class EmotionEngine(
    private val config: EmotionConfig,
    private val preprocessor: EmotionPreprocessor = EmotionPreprocessor(config),
) {
    private val weights = config.weights

    fun evaluate(
        sentence: String,
        terminal: String,
    ): EmotionResult {
        val text = sentence.trim()
        // 安全前置层只看当前句；不合适追加的内容直接返回中性。
        if (preprocessor.shouldSuppressAutoAppend(text)) return EmotionResult(Emotion.NEUTRAL, 0.0, 0.0)
        // 匹配用视图会屏蔽“麻烦”这类含情绪字的固定表达，偏移量与原文一致。
        val matched = preprocessor.maskForMatch(text)
        val scores = linkedMapOf<Mood, Double>()
        Mood.entries.forEach { scores[it] = 0.0 }
        var intensityExtra = 0.0
        var semanticEvidence = false
        val lexiconEvidence = mutableSetOf<Emotion>()

        // 标点只增强已有语义，不单独决定情绪类别。
        if (terminal.any { it == '？' || it == '?' }) intensityExtra += weights.questionPunct
        if (terminal.any { it == '！' || it == '!' }) intensityExtra += weights.exclamationPunct
        if (terminal.contains('…')) intensityExtra += weights.ellipsisPunct
        if (terminal.any { it == '～' || it == '~' }) intensityExtra += weights.tildePunct
        val exclamations = terminal.count { it == '！' || it == '!' }
        if (exclamations > 1) {
            intensityExtra +=
                min(
                    (exclamations - 1) * weights.repeatedExclamationIntensity,
                    weights.repeatedExclamationCap,
                )
        }

        // 2. 语气词
        val hasInterjection = config.interjections.any { text.contains(it) }
        if (hasInterjection) intensityExtra += weights.interjection

        // 3. 情绪词典（否定按词条就近生效，不再整句连坐）
        for (entry in config.lexicon) {
            val word = entry.words.asSequence()
                .filter { matched.contains(it) }
                .maxByOrNull { it.length } ?: continue
            val mood = resolveMood(entry) ?: continue
            val index = matched.indexOf(word)
            val value = if (preprocessor.isNegatedAt(matched, index)) -entry.weight else entry.weight
            if (value > 0.0) {
                semanticEvidence = true
                lexiconEvidence += mood.parent
            }
            add(scores, mood, value)
        }

        // 4. 程度副词
        val intensified = config.intensifiers.any { text.contains(it) }
        if (intensified) intensityExtra += weights.intensifierIntensity

        // 6. 句长
        val length = text.codePointCount(0, text.length)
        if (hasInterjection && length in 1..weights.shortSentenceMax) {
            intensityExtra += weights.shortSentenceCuteBonus
        }
        val longFactor =
            if (length >= weights.longSentenceChars) weights.longSentenceConfidenceFactor else 1.0

        // 7. 英文/符号
        for (entry in config.englishPatterns) {
            val word = entry.words.asSequence()
                .filter { matched.contains(it) }
                .maxByOrNull { it.length } ?: continue
            if (word.none { it.isLetterOrDigit() }) continue
            val mood = resolveMood(entry) ?: continue
            add(scores, mood, entry.weight)
            if (entry.weight > 0.0) semanticEvidence = true
        }

        // 9. 场景/话题词保留原有上下文识别能力，但标点和语气词不能单独触发。
        for (entry in config.topicWords) {
            if (entry.words.none { matched.contains(it) }) continue
            val mood = resolveMood(entry) ?: continue
            // 同一粗情绪已有明确词典证据时，不再重复叠加重叠的话题词权重。
            if (mood.parent in lexiconEvidence) continue
            add(scores, mood, entry.weight)
            if (entry.weight > 0.0) semanticEvidence = true
        }

        if (!semanticEvidence) return EmotionResult(Emotion.NEUTRAL, 0.0, 0.0)

        // 4'. 程度副词对最高情绪加成
        if (intensified) {
            topMood(scores)?.let { add(scores, it, weights.intensifierTopBonus) }
        }

        // 5. 重复字符
        if (hasRepeatedRun(text, weights.repeatCharMinRun)) {
            topMood(scores)?.let { add(scores, it, weights.repeatCharEmotion) }
            intensityExtra += weights.repeatCharIntensity
        }

        val coarse = coarseScores(scores)
        val top = topCoarse(coarse)
        val score = top?.let { coarse.getValue(it) } ?: 0.0
        val label =
            when {
                score <= 0.0 -> Emotion.NEUTRAL
                isTied(coarse) -> Emotion.NEUTRAL
                else -> top ?: Emotion.NEUTRAL
            }
        val mood =
            if (label == Emotion.NEUTRAL) {
                Mood.NEUTRAL
            } else {
                topMoodWithin(scores, label) ?: Mood.fromConfig(label.configName) ?: Mood.NEUTRAL
            }
        val intensity = (score + intensityExtra).coerceIn(0.0, 1.0)
        val confidence =
            if (score <= 0.0) {
                0.0
            } else {
                (1.0 - exp(-score)).coerceIn(0.0, 1.0) * longFactor
            }
        return EmotionResult(label, mood, intensity, confidence)
    }

    /** 词条可指定细类；未指定时按同名的 8 类粗情绪。 */
    private fun resolveMood(entry: com.osfans.trime.mneko.LexiconEntry): Mood? {
        val mood = Mood.fromConfig(entry.mood ?: entry.emotion) ?: return null
        val coarse = Emotion.fromConfig(entry.emotion) ?: return null
        return mood.takeIf { it.parent == coarse }
    }

    private fun add(
        scores: MutableMap<Mood, Double>,
        mood: Mood,
        value: Double,
    ) {
        if (value == 0.0) return
        scores[mood] = scores.getValue(mood) + value
    }

    /**
     * 粗类聚合时把细类负分钳到 0：否定只抹掉自身那条证据，
     * 不允许它抵消同粗类里其他正面证据（例如「才不害羞呢我真的好爱你」应保留 love）。
     */
    private fun coarseScores(scores: Map<Mood, Double>): Map<Emotion, Double> {
        val result = linkedMapOf<Emotion, Double>()
        for (emotion in Emotion.entries) {
            result[emotion] =
                Mood.entries
                    .asSequence()
                    .filter { it.parent == emotion }
                    .map { (scores[it] ?: 0.0).coerceAtLeast(0.0) }
                    .sum()
        }
        return result
    }

    private fun topCoarse(coarse: Map<Emotion, Double>): Emotion? {
        var best: Emotion? = null
        var bestScore = Double.NEGATIVE_INFINITY
        for (emotion in Emotion.entries) {
            val value = coarse.getValue(emotion)
            if (value > bestScore) {
                bestScore = value
                best = emotion
            }
        }
        return if (bestScore <= 0.0) null else best
    }

    private fun topMood(scores: Map<Mood, Double>): Mood? {
        var best: Mood? = null
        var bestScore = Double.NEGATIVE_INFINITY
        for (mood in Mood.entries) {
            val value = scores.getValue(mood)
            if (value > bestScore) {
                bestScore = value
                best = mood
            }
        }
        return if (bestScore <= 0.0) null else best
    }

    private fun topMoodWithin(
        scores: Map<Mood, Double>,
        parent: Emotion,
    ): Mood? {
        var best: Mood? = null
        var bestScore = Double.NEGATIVE_INFINITY
        for (mood in Mood.entries) {
            if (mood.parent != parent) continue
            val value = scores.getValue(mood)
            if (value > bestScore) {
                bestScore = value
                best = mood
            }
        }
        return if (bestScore <= 0.0) null else best
    }

    private fun isTied(coarse: Map<Emotion, Double>): Boolean {
        val highest = coarse.values.maxOrNull() ?: 0.0
        if (highest <= 0.0) return false
        return coarse.values.count { it == highest } > 1
    }

    private fun hasRepeatedRun(
        text: String,
        minRun: Int,
    ): Boolean {
        if (text.length < minRun) return false
        var run = 1
        for (i in 1 until text.length) {
            if (text[i] == text[i - 1]) {
                run++
                if (run >= minRun) return true
            } else {
                run = 1
            }
        }
        return false
    }

    companion object {
        /** 规则引擎实测预算（提示词 §7），超出时本次不出颜文字。 */
        const val BUDGET_MS: Long = 20L

        /** 规则 + 内置模型的预算（提示词 §7）。 */
        const val MODEL_BUDGET_MS: Long = 50L

        fun budgetExceeded(
            elapsedNanos: Long,
            budgetMs: Long = BUDGET_MS,
        ): Boolean = elapsedNanos > budgetMs * 1_000_000
    }
}
