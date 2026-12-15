/*
 * SPDX-FileCopyrightText: 2025 Mneko contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.osfans.trime.mneko

import android.os.Build
import android.view.inputmethod.ExtractedTextRequest
import android.view.inputmethod.InputConnection

class AndroidCommitSink(private val connection: InputConnection) : CommitSink {
    override fun read(limit: Int): EditorSnapshot? = runCatching {
        if (Build.VERSION.SDK_INT >= 31) {
            val s = connection.getSurroundingText(limit, limit, 0)
            if (s != null && s.offset >= 0) {
                return snapshot(s.text, s.offset, s.selectionStart, s.selectionEnd, limit)
            }
        }
        val request = ExtractedTextRequest().apply { hintMaxChars = limit * 2 }
        val e = connection.getExtractedText(request, 0) ?: return null
        if (e.partialStartOffset >= 0 && e.partialEndOffset > 0) return null
        snapshot(e.text ?: return null, e.startOffset, e.selectionStart, e.selectionEnd, limit)
    }.getOrNull()

    private fun snapshot(text: CharSequence, offset: Int, start: Int, end: Int, limit: Int): EditorSnapshot? {
        if (offset < 0 || start != end || start !in 0..text.length) return null
        if (offset > 0 && start < limit) return null
        return EditorSnapshot(
            offset + start,
            text.subSequence(maxOf(0, start - limit), start).toString(),
            text.subSequence(start, minOf(start + limit, text.length)).toString(),
        )
    }

    override fun moveTo(position: Int) = connection.setSelection(position, position)

    override fun deleteSurroundingText(beforeLength: Int) = connection.deleteSurroundingText(beforeLength, 0)

    override fun commitText(text: String) = connection.commitText(text, 1)
}
