/*
 * SPDX-FileCopyrightText: 2025 Mneko contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.osfans.trime.mneko

/** A bounded editor snapshot. Offsets and lengths use Android UTF-16 units. */
data class EditorSnapshot(val cursor: Int, val before: String, val after: String) {
    override fun toString() = "EditorSnapshot(cursor=$cursor)"
}

interface CommitSink {
    /** Null for unavailable offsets, a range selection or an inconsistent editor. */
    fun read(limit: Int): EditorSnapshot?
    fun moveTo(position: Int): Boolean
    fun deleteSurroundingText(beforeLength: Int): Boolean
    /** Empty only the verified suffix range ending at [expected]'s caret. */
    fun clearRange(start: Int, expected: EditorSnapshot, limit: Int): Boolean
    fun commitText(text: String): Boolean
}

enum class InjectResult { APPLIED, ABORTED, UNCERTAIN }

data class InjectOutcome(
    val result: InjectResult,
    val insertedSuffix: String? = null,
    val cursorAdvance: Int = 0,
)

/** Never delete punctuation. A failed or ambiguous write is never retried. */
class TextInjector {
    private val abort = InjectOutcome(InjectResult.ABORTED)
    private val uncertain = InjectOutcome(InjectResult.UNCERTAIN)

    fun inject(
        sink: CommitSink,
        terminal: String,
        meowCore: String,
        separator: String,
        mode: InsertMode,
        limit: Int,
        expected: EditorSnapshot? = null,
    ): InjectOutcome {
        if (meowCore.isEmpty()) return abort
        return try {
            val original = sink.read(limit) ?: return abort
            if (expected != null && original != expected) return abort
            if (!original.before.endsWith(terminal)) return abort
            val mark = if (mode == InsertMode.BEFORE_TERMINAL) terminal else ""
            val suffix = if (mode == InsertMode.AFTER_TERMINAL) separator + meowCore else meowCore
            val start = original.cursor - mark.length
            val left = original.before.dropLast(mark.length)
            val right = (mark + original.after).take(limit)
            val insertionPoint = if (mark.isNotEmpty()) {
                val moved = sink.moveTo(start)
                val actual = sink.read(limit) ?: return uncertain
                if (actual == original) return abort
                if (actual.cursor != start || !actual.before.endsWith(left) || actual.after != right) return uncertain
                if (!moved) return restore(sink, original, mark, limit)
                actual
            } else {
                original
            }

            // An editor may accept a prefix even when the return value is false.
            val accepted = sink.commitText(suffix)
            val actual = sink.read(limit) ?: return uncertain
            val count = actual.cursor - start
            if (count !in 0..suffix.length || actual.after != right) return uncertain
            val inserted = suffix.take(count)
            if (count > limit || actual.before != (insertionPoint.before + inserted).takeLast(limit)) return uncertain
            if (!accepted || count != suffix.length) {
                if (count > 0) {
                    // A successful return can mean the request was only queued. Trust readback.
                    sink.deleteSurroundingText(count)
                    val afterDelete = sink.read(limit) ?: return uncertain
                    if (afterDelete == actual) {
                        // Exactly one fallback, only if the entire observed fragment is unchanged.
                        if (!sink.clearRange(start, actual, limit)) return uncertain
                        if (sink.read(limit) != insertionPoint) return uncertain
                    } else if (afterDelete != insertionPoint) {
                        // Partial deletion or an external edit: never guess another range.
                        return uncertain
                    }
                }
                return restore(sink, original, mark, limit)
            }
            if (mark.isNotEmpty()) {
                val end = original.cursor + suffix.length
                if (!sink.moveTo(end)) return uncertain
                val final = sink.read(limit) ?: return uncertain
                if (final != EditorSnapshot(end, (left + suffix + mark).takeLast(limit), original.after)) return uncertain
            }
            InjectOutcome(InjectResult.APPLIED, suffix, suffix.length)
        } catch (_: Throwable) {
            uncertain
        }
    }

    private fun restore(sink: CommitSink, original: EditorSnapshot, mark: String, limit: Int): InjectOutcome {
        if (mark.isNotEmpty() && !sink.moveTo(original.cursor)) return uncertain
        return if (sink.read(limit) == original) abort else uncertain
    }
}
