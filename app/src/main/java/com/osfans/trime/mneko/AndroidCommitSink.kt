/*
 * SPDX-FileCopyrightText: 2025 Mneko contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.osfans.trime.mneko

import android.view.inputmethod.InputConnection

/**
 * 唯一触碰 Android [InputConnection] 的类；其余 Mneko 逻辑保持纯 JVM 可测。
 * 所有异常一律吞掉并返回失败，绝不向上抛出。
 */
class AndroidCommitSink(
    private val connection: InputConnection,
) : CommitSink {
    override fun getTextBeforeCursor(length: Int): String? =
        try {
            connection.getTextBeforeCursor(length, 0)?.toString()
        } catch (_: Throwable) {
            null
        }

    override fun getTextAfterCursor(length: Int): String? =
        try {
            connection.getTextAfterCursor(length, 0)?.toString()
        } catch (_: Throwable) {
            null
        }

    override fun deleteSurroundingText(beforeLength: Int): Boolean =
        try {
            connection.deleteSurroundingText(beforeLength, 0)
            true
        } catch (_: Throwable) {
            false
        }

    override fun commitText(text: String): Boolean =
        try {
            connection.commitText(text, 1)
        } catch (_: Throwable) {
            false
        }
}
