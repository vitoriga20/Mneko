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

    /**
     * 颜文字里常用的排版装饰符号（♡ ★ ✧ ♪ 等），呈现为单色字形而非 Emoji。
     *
     * 与 `materials/kaomoji/tools/collect.py` 的 `DECORATIVE_SYMBOLS`、
     * `tools/check_hardcode.py` 的同名常量保持同一份清单。
     */
    private val DECORATIVE_SYMBOLS: Set<Char> = "♡♥★☆✧✦✩✪✿❀♪♫✎✏✓✔✕✖※".toSet()

    fun containsEmoji(text: String): Boolean {
        var i = 0
        while (i < text.length) {
            val ch = text[i]
            val cp = text.codePointAt(i)
            if (ch !in DECORATIVE_SYMBOLS &&
                (cp in 0x1F000..0x1FAFF ||
                    cp in 0x2600..0x27BF ||
                    cp in 0xFE00..0xFE0F ||
                    cp in 0x1F3FB..0x1F3FF ||
                    cp == 0x200D)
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
