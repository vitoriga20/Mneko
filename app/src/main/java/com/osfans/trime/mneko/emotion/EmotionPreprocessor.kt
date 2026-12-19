/*
 * SPDX-FileCopyrightText: 2025 Mneko contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.osfans.trime.mneko.emotion

import com.osfans.trime.mneko.EmotionConfig
import com.osfans.trime.mneko.EmotionModifierConfig
import com.osfans.trime.mneko.EmotionSafetyConfig

/** 规则与模型共用的单句安全前置层；不读取聊天记录或上一条消息。 */
class EmotionPreprocessor(config: EmotionConfig) {
    private val modifiers: EmotionModifierConfig = config.modifiers
    private val safety: EmotionSafetyConfig = config.safety
    private val exclusions = modifiers.nonNegationPhrases.filter { it.isNotEmpty() }
    private val negators = modifiers.negators.filter { it.isNotEmpty() }
    private val quoteMarkers = modifiers.quoteMarkers.filter { it.isNotEmpty() }
    private val substringExclusions = modifiers.substringExclusions.filter { it.isNotEmpty() }
    private val protectedTopics = safety.protectedTopics.filter { it.isNotEmpty() }
    private val questionMarkers = safety.questionMarkers.filter { it.isNotEmpty() }
    private val selfPersonMarkers = safety.selfPersonMarkers.filter { it.isNotEmpty() }
    private val otherPersonMarkers = safety.otherPersonMarkers.filter { it.isNotEmpty() }
    private val ironyMarkers = safety.ironyMarkers.filter { it.isNotEmpty() }
    private val ironyPositiveMarkers = safety.ironyPositiveMarkers.filter { it.isNotEmpty() }
    private val ironyNegativeMarkers = safety.ironyNegativeMarkers.filter { it.isNotEmpty() }
    private val ironyContrastMarkers = safety.ironyContrastMarkers.filter { it.isNotEmpty() }
    private val scope = modifiers.negationScopeChars
    private val subjectScope = safety.subjectScopeChars

    private val promptOnlyWords = config.promptOnlyWords.filter { it.isNotEmpty() }

    private val emotionWords =
        config.lexicon.flatMap { it.words }
            .filter { it.isNotEmpty() }
            .distinct()
            .sortedByDescending { it.length }

    private val kaomojiPattern =
        Regex(
            """(?:[（(][^（）()]{0,12}(?:[ω▽﹏╥ಥ∀≧≦◕＞＜˙∩ノ≖ᗜ╯]|[-－ー_＿]{3,})[^（）()]{0,12}[）)]|(?<![A-Za-z0-9])(?:T_T|QAQ|qwq|QWQ|orz|XD|xD|:-?\)|:-?\(|;-?\))(?![A-Za-z0-9]))""",
            RegexOption.IGNORE_CASE,
        )

    fun maskForMatch(sentence: String): String {
        if (substringExclusions.isEmpty()) return sentence
        var current = sentence
        for (phrase in substringExclusions) {
            if (current.contains(phrase)) current = current.replace(phrase, MASK.repeat(phrase.length))
        }
        return current
    }

    fun isQuoted(sentence: String): Boolean = quoteMarkers.any { sentence.contains(it) }

    /** 语义可作为猫猫提示，但仅凭这类词不自动改写用户要发送的文字。 */
    fun requiresUserConfirmation(sentence: String): Boolean = promptOnlyWords.any { sentence.contains(it) }

    fun isNegatedAt(text: String, wordStart: Int): Boolean {
        if (wordStart <= 0) return false
        val from = (wordStart - scope - 4).coerceAtLeast(0)
        if (from >= wordStart) return false
        var prefix = text.substring(from, wordStart)
        val clauseBoundaries = listOf("但是", "不过", "可是", "然而", "而是", "只是", "但", "却")
        val boundary = clauseBoundaries
            .map { it to prefix.lastIndexOf(it) }
            .filter { it.second >= 0 }
            .maxByOrNull { it.second }
        if (boundary != null) prefix = prefix.substring(boundary.second + boundary.first.length)
        for (phrase in exclusions) {
            if (prefix.contains(phrase)) prefix = prefix.replace(phrase, MASK.repeat(phrase.length))
        }
        return negators.any { negator ->
            Regex("${Regex.escape(negator)}.{0,$scope}$").containsMatchIn(prefix)
        }
    }

    fun isQuestionAboutMood(sentence: String): Boolean {
        val hasQuestionMarker =
            sentence.contains('?') || sentence.contains('？') ||
                questionMarkers.any { sentence.contains(it) }
        return hasQuestionMarker && emotionWords.any { sentence.contains(it) }
    }

    fun isAttributedToOther(sentence: String): Boolean {
        val text = maskForMatch(sentence)
        for (word in emotionWords) {
            var index = text.indexOf(word)
            while (index >= 0) {
                val from = (index - subjectScope).coerceAtLeast(0)
                val prefix = text.substring(from, index)
                val lastSelf = selfPersonMarkers.maxOfOrNull { prefix.lastIndexOf(it) } ?: -1
                val lastOther = otherPersonMarkers.maxOfOrNull { prefix.lastIndexOf(it) } ?: -1
                if (lastOther >= 0 && lastOther > lastSelf) return true
                index = text.indexOf(word, index + word.length)
            }
        }
        return false
    }

    fun isProtectedContent(sentence: String): Boolean =
        protectedTopics.any { sentence.contains(it) } || URL_PATTERN.containsMatchIn(sentence)

    fun isSarcastic(sentence: String): Boolean {
        if (ironyMarkers.any { sentence.contains(it) }) return true
        if (ironyPositiveMarkers.none { sentence.contains(it) }) return false
        val negative = ironyNegativeMarkers.any { marker -> hasUnnegatedMarker(sentence, marker) }
        return negative && ironyContrastMarkers.any { sentence.contains(it) }
    }

    private fun hasUnnegatedMarker(text: String, marker: String): Boolean {
        var index = text.indexOf(marker)
        while (index >= 0) {
            if (!isNegatedAt(text, index)) return true
            index = text.indexOf(marker, index + 1)
        }
        return false
    }

    fun containsExistingExpression(sentence: String): Boolean {
        if (kaomojiPattern.containsMatchIn(sentence)) return true
        var index = 0
        while (index < sentence.length) {
            val codePoint = sentence.codePointAt(index)
            if (isEmojiCodePoint(codePoint)) return true
            index += Character.charCount(codePoint)
        }
        return false
    }

    fun shouldSuppressAutoAppend(sentence: String): Boolean {
        val text = sentence.trim()
        return text.isBlank() ||
            isQuoted(text) ||
            negatesOnlyEmotion(text) ||
            isQuestionAboutMood(text) ||
            isAttributedToOther(text) ||
            isProtectedContent(text) ||
            isSarcastic(text) ||
            containsExistingExpression(text)
    }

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

    private fun isEmojiCodePoint(codePoint: Int): Boolean =
        codePoint in 0x1F000..0x1FAFF ||
            codePoint in 0x2600..0x27BF ||
            codePoint in 0xFE00..0xFE0F ||
            codePoint in 0x1F3FB..0x1F3FF ||
            codePoint == 0x200D

    private companion object {
        const val MASK = "\uE000"
        val URL_PATTERN = Regex("https?://\\S+", RegexOption.IGNORE_CASE)
    }
}
