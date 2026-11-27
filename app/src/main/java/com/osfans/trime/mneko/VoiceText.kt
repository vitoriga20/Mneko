/*
 * SPDX-FileCopyrightText: 2025 Mneko contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.osfans.trime.mneko

/**
 * 语音识别结果整理：中文分词空格来自识别引擎，按"空格任一侧是中日韩文字或标点"删除；
 * 英文单词之间的空格保留为单个半角空格。
 */
object VoiceText {
    private const val CJK_PUNCT = "，。！？、；：（）【】《》“”‘’…—～·"

    fun compact(text: String): String {
        val sb = StringBuilder(text.length)
        var i = 0
        while (i < text.length) {
            val c = text[i]
            if (c.isWhitespace()) {
                var j = i
                while (j < text.length && text[j].isWhitespace()) j++
                val prev = sb.lastOrNull()
                val next = text.getOrNull(j)
                if (isCjk(prev) || isCjk(next)) {
                    i = j
                    continue
                }
                if (sb.isNotEmpty() && sb.last() != ' ') sb.append(' ')
                i = j
                continue
            }
            sb.append(c)
            i++
        }
        return sb.toString().trim()
    }

    private fun isCjk(c: Char?): Boolean {
        if (c == null) return false
        val code = c.code
        return code in 0x3400..0x4DBF ||
            code in 0x4E00..0x9FFF ||
            code in 0xF900..0xFAFF ||
            CJK_PUNCT.indexOf(c) >= 0
    }
}
