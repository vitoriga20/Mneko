/*
 * SPDX-FileCopyrightText: 2025 Mneko contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.osfans.trime.mneko

import android.os.Build
import android.view.inputmethod.ExtractedTextRequest
import android.view.inputmethod.InputConnection

class AndroidCommitSink(private val connection: InputConnection) : CommitSink {
    override fun read(limit: Int): EditorSnapshot? = readWindow(limit, 0)

    // For a verified replacement, include the selected text in the left anchor.
    private fun readWindow(limit: Int, selectionLength: Int): EditorSnapshot? = runCatching {
        if (Build.VERSION.SDK_INT >= 31) {
            val s = connection.getSurroundingText(limit, limit, 0)
            if (s != null && s.offset >= 0) {
                return snapshot(s.text, s.offset, s.selectionStart, s.selectionEnd, limit, selectionLength)
            }
        }
        val request = ExtractedTextRequest().apply { hintMaxChars = limit * 2 }
        val e = connection.getExtractedText(request, 0) ?: return null
        if (e.partialStartOffset >= 0 && e.partialEndOffset > 0) return null
        snapshot(e.text ?: return null, e.startOffset, e.selectionStart, e.selectionEnd, limit, selectionLength)
    }.getOrNull()

    private fun snapshot(
        text: CharSequence,
        offset: Int,
        start: Int,
        end: Int,
        limit: Int,
        selectionLength: Int,
    ): EditorSnapshot? {
        if (offset < 0 || start !in 0..text.length || end !in start..text.length || end - start != selectionLength) return null
        if (offset > 0 && end < limit) return null
        return EditorSnapshot(
            offset + end,
            text.subSequence(maxOf(0, end - limit), end).toString(),
            text.subSequence(end, minOf(end + limit, text.length)).toString(),
        )
    }

    override fun moveTo(position: Int) = connection.setSelection(position, position)

    override fun deleteSurroundingText(beforeLength: Int) = connection.deleteSurroundingText(beforeLength, 0)

    override fun clearRange(start: Int, expected: EditorSnapshot, limit: Int): Boolean {
        val length = expected.cursor - start
        if (start < 0 || length !in 1..expected.before.length) return false
        if (Build.VERSION.SDK_INT >= 34) {
            return connection.replaceText(start, expected.cursor, "", 1, null)
        }
        // Older Android versions have no range replacement. Never commit to an unverified selection.
        if (!connection.setSelection(start, expected.cursor)) return false
        if (readWindow(limit, length) != expected) return false
        return connection.commitText("", 1)
    }

    override fun commitText(text: String) = connection.commitText(text, 1)
}
