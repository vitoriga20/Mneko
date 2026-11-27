/*
 * SPDX-FileCopyrightText: 2025 Mneko contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.osfans.trime.mneko

/**
 * 颜文字条目的共用红线：配置内精选与内置材料库走同一套校验，避免两处各写一份。
 */
internal object KaomojiRules {
    /** 提示词 §5：单条长度上限（按 Unicode 码点）。 */
    const val MAX_CODE_POINTS: Int = 16

    fun containsEmoji(text: String): Boolean {
        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            if (cp in 0x1F000..0x1FAFF ||
                cp in 0x2600..0x27BF ||
                cp in 0xFE00..0xFE0F ||
                cp in 0x1F3FB..0x1F3FF ||
                cp == 0x200D
            ) {
                return true
            }
            i += Character.charCount(cp)
        }
        return false
    }

    fun isUsable(
        text: String,
        maxCodePoints: Int = MAX_CODE_POINTS,
    ): Boolean {
        if (text.isBlank()) return false
        if (text.codePointCount(0, text.length) > maxCodePoints) return false
        if (text.any { it == '\n' || it == '\t' }) return false
        return !containsEmoji(text)
    }
}
