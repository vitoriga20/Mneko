/*
 * SPDX-FileCopyrightText: 2025 Mneko contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.osfans.trime.mneko

import java.text.Normalizer

/**
 * 维护当前句缓冲、句末标点串、自插入后缀与幂等键。
 *
 * 首选实现 A（getTextBeforeCursor 现算）；A 不可用时由 [MnekoCommitter] 使用
 * [appendCommit] 维护的缓冲 B。
 */
class SentenceTracker(
    private val terminalChars: String,
    private val terminalMaxChars: Int,
    private val maxScanChars: Int,
    private val meowToken: String,
) {
    data class Extracted(
        /** 不含句末标点、不含换行。 */
        val sentence: String,
        /** 连续的句末标点串，可为空。 */
        val terminal: String,
    )

    var injectedSuffix: String = ""
        private set

    var lastAppliedKey: Long? = null
        private set

    /** B 缓冲：仅当宿主不支持 getTextBeforeCursor 时使用。 */
    private val fallbackBuffer = StringBuilder()

    var usesFallback: Boolean = false

    /** 用最近一次提交文本增量维护 B 缓冲。 */
    fun appendCommit(text: String) {
        fallbackBuffer.append(text)
    }

    fun fallbackText(): String = fallbackBuffer.toString()

    fun reset(fieldInstanceId: Long) {
        this.fieldInstanceId = fieldInstanceId
        lastAppliedKey = null
        fallbackBuffer.setLength(0)
        usesFallback = false
        // injectedSuffix 跨字段保留：键盘重新出现时仍需识别“上一轮已插入的后缀”，
        // 避免同一句话在失焦/重新聚焦后重复追加。
    }

    var fieldInstanceId: Long = -1L
        private set

    fun hasPriorApplication(key: Long): Boolean = lastAppliedKey == key

    fun markApplied(key: Long, suffix: String) {
        lastAppliedKey = key
        injectedSuffix = suffix
    }

    fun hasTerminalEnding(text: String): Boolean {
        val last = text.lastOrNull() ?: return false
        return terminalChars.indexOf(last) >= 0
    }

    /**
     * 从光标前文本提取当前句与句末标点串。
     * @return null 表示文本不可用（调用方切换到 B 缓冲）。
     */
    fun extract(textBeforeCursor: String?): Extracted? {
        if (textBeforeCursor == null) return null
        val text = textBeforeCursor
        var terminalStart = text.length
        while (terminalStart > 0 && terminalChars.indexOf(text[terminalStart - 1]) >= 0) {
            terminalStart--
        }
        val rawTerminalCount = text.length - terminalStart
        val keep = minOf(rawTerminalCount, terminalMaxChars)
        val terminal = if (keep > 0) text.takeLast(keep) else ""
        val sentenceEnd = text.length - keep
        // 扫描起点固定在非标点内容末尾，保证超过上限的标点仍留在 sentence 内。
        var start = terminalStart
        while (start > 0) {
            val ch = text[start - 1]
            if (ch == '\n' || terminalChars.indexOf(ch) >= 0) break
            if (sentenceEnd - start >= maxScanChars) break
            start--
        }
        return Extracted(text.substring(start, sentenceEnd), terminal)
    }

    /** NFC 归一化 + 去首尾空白；不改动标点（标点已在外层剥离）。 */
    fun normalize(sentence: String): String {
        var result = Normalizer.normalize(sentence, Normalizer.Form.NFC)
        if (injectedSuffix.isNotEmpty() && result.endsWith(injectedSuffix)) {
            result = result.dropLast(injectedSuffix.length)
        }
        return result.trim()
    }

    fun endsWithMeow(sentence: String): Boolean {
        val normalized = Normalizer.normalize(sentence, Normalizer.Form.NFKC)
        val token = Normalizer.normalize(meowToken, Normalizer.Form.NFKC)
        return normalized.endsWith(token)
    }

    fun keyOf(fieldInstanceId: Long, normalizedSentence: String): Long =
        fieldInstanceId * 31L + Hashing.crc32(normalizedSentence)
}
