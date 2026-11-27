/*
 * SPDX-FileCopyrightText: 2025 Mneko contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.osfans.trime.mneko

import com.osfans.trime.mneko.emotion.Mood

/**
 * 确定性选取：crc32(normalize(sentence)) % variants.size。
 *
 * 先按 12 类细情绪取变体；细分类为空时回退到粗情绪（例如 love/shy/fear/pain 没有材料时
 * 仍能用 cute/sad 的变体）。neutral 只用手挑的中性精选，材料库对应分类不参与，
 * 精选也为空时才返回 null。normalize 由 [SentenceTracker.normalize] 提供。
 */
class KaomojiSelector(
    private val kaomoji: Map<String, List<String>>,
) {
    fun select(
        mood: Mood,
        normalizedSentence: String,
    ): String? {
        val fine = kaomoji[mood.configName].orEmpty()
        if (fine.isNotEmpty()) return pick(fine, normalizedSentence)
        if (mood.isNeutral) return null
        val parent = kaomoji[mood.parent.configName].orEmpty()
        return pick(parent, normalizedSentence)
    }

    private fun pick(
        variants: List<String>,
        normalizedSentence: String,
    ): String? {
        if (variants.isEmpty()) return null
        val index = (Hashing.crc32(normalizedSentence) % variants.size).toInt()
        return variants[index]
    }
}
