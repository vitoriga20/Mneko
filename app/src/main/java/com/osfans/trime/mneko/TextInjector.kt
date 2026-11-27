/*
 * SPDX-FileCopyrightText: 2025 Mneko contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.osfans.trime.mneko

/** 把 InputConnection 收敛成可单测的最小接口。 */
interface CommitSink {
    fun getTextBeforeCursor(length: Int): String?

    /** 光标后文本；无法获取时返回 null（视为光标在末尾）。 */
    fun getTextAfterCursor(length: Int): String? = null

    fun deleteSurroundingText(beforeLength: Int): Boolean

    fun commitText(text: String): Boolean
}

enum class InjectResult {
    APPLIED,
    ABORTED,
}

data class InjectOutcome(
    val result: InjectResult,
    /** 本次实际插入、且需从句子中剥离的后缀（不含句末标点）；未应用时为 null。 */
    val insertedSuffix: String?,
    /** 光标实际前进的 UTF-16 长度，用于粘贴检测。 */
    val cursorAdvance: Int,
)

/**
 * 注入、复核、回滚与降级。全部异常路径只返回 [InjectResult.ABORTED]，不抛出。
 */
class TextInjector {
    /** 本进程内检测到 deleteSurroundingText 无效后不再重试 before_terminal。 */
    var downgraded: Boolean = false
        private set

    fun inject(
        sink: CommitSink,
        terminal: String,
        meowCore: String,
        separator: String,
        mode: InsertMode,
    ): InjectOutcome {
        if (meowCore.isEmpty()) return abort()
        return try {
            if (mode == InsertMode.BEFORE_TERMINAL && terminal.isNotEmpty() && !downgraded) {
                injectBeforeTerminal(sink, terminal, meowCore)
            } else {
                // 光标后无标点（句中）时不补分隔符，避免凭空多出空格。
                val lead = if (mode == InsertMode.AFTER_TERMINAL) separator else ""
                injectAfterTerminal(sink, meowCore, lead)
            }
        } catch (_: Throwable) {
            abort()
        }
    }

    private fun injectBeforeTerminal(
        sink: CommitSink,
        terminal: String,
        meowCore: String,
    ): InjectOutcome {
        val expected = meowCore + terminal
        val readSize = expected.length * 2 + VERIFY_EXTRA
        val beforeDeleteLength = readLength(sink, readSize)
        sink.deleteSurroundingText(terminal.length)
        val afterDeleteLength = readLength(sink, readSize)
        val deleted = if (beforeDeleteLength != null && afterDeleteLength != null) {
            (beforeDeleteLength - afterDeleteLength).coerceAtLeast(0)
        } else {
            terminal.length
        }

        if (!sink.commitText(expected)) return abort()
        val tail = sink.getTextBeforeCursor(readSize)
            ?: return InjectOutcome(InjectResult.APPLIED, meowCore, expected.length)
        val insertedLength =
            if (afterDeleteLength != null) {
                (tail.length - afterDeleteLength).coerceIn(0, expected.length)
            } else {
                expected.length
            }
        if (!tail.endsWith(expected)) {
            // 被 maxLength 截断或宿主忽略提交：回滚插入，并恢复被删掉的标点。
            if (insertedLength > 0) sink.deleteSurroundingText(insertedLength)
            if (deleted > 0) sink.commitText(terminal)
            return abort()
        }
        val prefix = tail.dropLast(expected.length)
        if (deleted == 0 && prefix.endsWith(terminal)) {
            // 删除无效：删掉本次插入，降级为 after_terminal 只补一次。
            sink.deleteSurroundingText(insertedLength.coerceAtLeast(meowCore.length))
            if (!sink.commitText(meowCore)) return abort()
            val check = sink.getTextBeforeCursor(meowCore.length + VERIFY_EXTRA)
            downgraded = true
            return if (check == null || check.endsWith(meowCore)) {
                InjectOutcome(InjectResult.APPLIED, meowCore, meowCore.length)
            } else {
                abort()
            }
        }
        return InjectOutcome(InjectResult.APPLIED, meowCore, expected.length)
    }

    private fun injectAfterTerminal(
        sink: CommitSink,
        meowCore: String,
        lead: String,
    ): InjectOutcome {
        val expected = lead + meowCore
        val readSize = expected.length * 2 + VERIFY_EXTRA
        val beforeLength = readLength(sink, readSize)
        if (!sink.commitText(expected)) return abort()
        val tail = sink.getTextBeforeCursor(readSize)
            ?: return InjectOutcome(InjectResult.APPLIED, expected, expected.length)
        val insertedLength =
            if (beforeLength != null) (tail.length - beforeLength).coerceIn(0, expected.length) else expected.length
        if (!tail.endsWith(expected)) {
            if (insertedLength > 0) sink.deleteSurroundingText(insertedLength)
            return abort()
        }
        return InjectOutcome(InjectResult.APPLIED, expected, expected.length)
    }

    private fun readLength(
        sink: CommitSink,
        size: Int,
    ): Int? = sink.getTextBeforeCursor(size)?.length

    private fun abort(): InjectOutcome = InjectOutcome(InjectResult.ABORTED, null, 0)

    private companion object {
        const val VERIFY_EXTRA = 4
    }
}
