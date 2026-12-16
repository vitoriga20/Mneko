/*
 * SPDX-FileCopyrightText: 2025 Mneko contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.osfans.trime.mneko

import com.osfans.trime.mneko.emotion.EmotionModel
import com.osfans.trime.mneko.emotion.EmotionPreprocessor

object TestFixtures {
    fun config(name: String = "mneko/mneko_config.test.json"): MnekoConfig {
        val stream =
            TestFixtures::class.java.classLoader!!.getResourceAsStream(name)
                ?: error("missing test config $name")
        return MnekoConfigLoader.load(stream)
            ?: error("invalid test config $name")
    }

    fun preprocessor(name: String = "mneko/mneko_config.test.json"): EmotionPreprocessor =
        EmotionPreprocessor(config(name).emotion)

    fun context(
        inputType: Int = AndroidInputTypes.TYPE_CLASS_TEXT,
        imeOptions: Int = 0,
        packageName: String = "com.example.chat",
        asciiMode: Boolean = false,
    ): MnekoContext =
        MnekoContext(
            inputType = inputType,
            imeOptions = imeOptions,
            packageName = packageName,
            asciiMode = asciiMode,
        )

    fun committer(
        config: MnekoConfig = config(),
        model: EmotionModel? = null,
    ): MnekoCommitter =
        MnekoCommitter(config, model).also {
            it.onEditorStarted()
            it.onContextUpdated(context())
        }
}

/** 模拟光标位于 [cursor] 处的编辑器。 */
class FakeTextSink(
    initial: String,
    cursorIndex: Int = initial.length,
) : CommitSink {
    val text = StringBuilder(initial)
    var cursor: Int = cursorIndex
    var ignoreDeletes: Boolean = false
    var ignoreDeletesOnce: Boolean = false
    var ignoreRangeClears = false
    var rangeClears = 0

    /** 非空时，写入总长度不会超过该值（模拟 maxLength）。 */
    var maxTextLength: Int? = null

    var ignoreMoves = false
    var unreadable = false
    var writes = 0
    var reads = 0
    var deletes = 0

    override fun read(limit: Int): EditorSnapshot? {
        reads++
        if (unreadable) return null
        return EditorSnapshot(cursor, text.substring(0, cursor).takeLast(limit), text.substring(cursor).take(limit))
    }

    override fun moveTo(position: Int): Boolean {
        if (!ignoreMoves) cursor = position
        return true
    }

    override fun deleteSurroundingText(beforeLength: Int): Boolean {
        deletes++
        if (ignoreDeletes) return true
        if (ignoreDeletesOnce) {
            ignoreDeletesOnce = false
            return true
        }
        val start = (cursor - beforeLength).coerceAtLeast(0)
        text.delete(start, cursor)
        cursor = start
        return true
    }

    override fun clearRange(start: Int, expected: EditorSnapshot, limit: Int): Boolean {
        rangeClears++
        if (read(limit) != expected) return false
        if (!ignoreRangeClears) {
            text.delete(start, expected.cursor)
            cursor = start
        }
        return true
    }

    override fun commitText(text: String): Boolean {
        writes++
        var value = text
        maxTextLength?.let { limit ->
            val room = (limit - this.text.length).coerceAtLeast(0)
            if (value.length > room) value = value.substring(0, room)
        }
        this.text.insert(cursor, value)
        cursor += value.length
        return true
    }

    fun snapshot(): String = text.toString()
}
