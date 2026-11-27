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
        fieldInstanceId: Long = 1L,
    ): MnekoContext =
        MnekoContext(
            inputType = inputType,
            imeOptions = imeOptions,
            packageName = packageName,
            asciiMode = asciiMode,
            fieldInstanceId = fieldInstanceId,
        )

    fun committer(
        config: MnekoConfig = config(),
        fieldInstanceId: Long = 1L,
        model: EmotionModel? = null,
    ): MnekoCommitter =
        MnekoCommitter(config, model).also {
            it.onEditorStarted(fieldInstanceId)
            it.onContextUpdated(context(fieldInstanceId = fieldInstanceId))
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

    /** 非空时，写入总长度不会超过该值（模拟 maxLength）。 */
    var maxTextLength: Int? = null

    override fun getTextBeforeCursor(length: Int): String? = text.substring(0, cursor).takeLast(length)

    override fun getTextAfterCursor(length: Int): String? = text.substring(cursor).take(length)

    override fun deleteSurroundingText(beforeLength: Int): Boolean {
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

    override fun commitText(text: String): Boolean {
        var value = text
        maxTextLength?.let { limit ->
            val room = (limit - cursor).coerceAtLeast(0)
            if (value.length > room) value = value.substring(0, room)
        }
        this.text.insert(cursor, value)
        cursor += value.length
        return true
    }

    fun snapshot(): String = text.toString()
}
