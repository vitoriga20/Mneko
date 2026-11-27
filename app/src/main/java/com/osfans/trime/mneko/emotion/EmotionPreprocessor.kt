/*
 * SPDX-FileCopyrightText: 2025 Mneko contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.osfans.trime.mneko.emotion

import com.osfans.trime.mneko.EmotionConfig
import com.osfans.trime.mneko.EmotionModifierConfig

/**
 * 情绪判定的共享前置层：在规则与模型之前统一处理「否定」和「转述」。
 *
 * 规则侧用它修正词条得分，融合层用它阻止模型在否定/转述句上接管。
 * 纯无状态实现，词表、否定窗口与排除项全部来自 [EmotionConfig.modifiers]。
 */
class EmotionPreprocessor(
    config: EmotionConfig,
) {
    private val modifiers: EmotionModifierConfig = config.modifiers
    private val exclusions: Set<String> = modifiers.nonNegationPhrases.toSet()

    /** 长词在前，保证最长匹配优先（避免「差不多」里的「不」被误判为否定）。 */
    private val phrases: List<String> =
        (modifiers.negators + modifiers.nonNegationPhrases)
            .filter { it.isNotEmpty() }
            .distinct()
            .sortedByDescending { it.length }

    private val quoteMarkers: List<String> = modifiers.quoteMarkers.filter { it.isNotEmpty() }
    private val substringExclusions: List<String> =
        modifiers.substringExclusions.filter { it.isNotEmpty() }
    private val scope: Int = modifiers.negationScopeChars

    /** 只取会被否定的词源：词典词条。主题词与英文符号不参与否定判断。 */
    private val emotionWords: List<String> =
        config.lexicon
            .flatMap { it.words }
            .filter { it.isNotEmpty() }
            .distinct()
            .sortedByDescending { it.length }

    /**
     * 把会被误认成情绪词的短语替换为等长占位符，保证偏移量不变。
     * 例如「麻烦你转告」不应命中 angry 的「烦」。
     */
    fun maskForMatch(sentence: String): String {
        if (substringExclusions.isEmpty()) return sentence
        var current = sentence
        for (phrase in substringExclusions) {
            if (!current.contains(phrase)) continue
            current = current.replace(phrase, MASK.repeat(phrase.length))
        }
        return current
    }

    /** 整句是否为转述/引用，即情绪属于别人而不是说话人。 */
    fun isQuoted(sentence: String): Boolean = quoteMarkers.any { sentence.contains(it) }

    /**
     * 以 [wordStart] 为界的情绪词是否被否定：只看左侧 [scope] 个字符的末尾，
     * 最长匹配穿透词组，命中排除项则不算否定。
     */
    fun isNegatedAt(
        text: String,
        wordStart: Int,
    ): Boolean {
        if (wordStart <= 0) return false
        val from = (wordStart - scope).coerceAtLeast(0)
        if (from >= wordStart) return false
        val prefix = text.substring(from, wordStart)
        val hit = phrases.firstOrNull { prefix.endsWith(it) } ?: return false
        return hit !in exclusions
    }

    /** 句中的情绪词全部被否定，且确实存在被否定的词。 */
    fun negatesOnlyEmotion(sentence: String): Boolean {
        val text = maskForMatch(sentence)
        var negated = false
        for (word in emotionWords) {
            var index = text.indexOf(word)
            while (index >= 0) {
                if (isNegatedAt(text, index)) {
                    negated = true
                } else {
                    return false
                }
                index = text.indexOf(word, index + 1)
            }
        }
        return negated
    }

    private companion object {
        /** Unicode 私用区字符，正常文本不会出现，也不参与任何情绪词。 */
        const val MASK = "\uE000"
    }
}
