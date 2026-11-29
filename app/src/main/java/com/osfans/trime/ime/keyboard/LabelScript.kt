/*
 * SPDX-FileCopyrightText: 2025 Mneko contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.osfans.trime.ime.keyboard

import com.osfans.trime.core.data.DataManager
import timber.log.Timber
import java.io.File

/**
 * 键盘文案的简繁显示转换。
 *
 * 主题配置只维护一套简体文案，繁体模式下由这里统一转成繁体，
 * 避免在每个按键上重复维护繁简两份 label。
 *
 * 词表直接读取 OpenCC 的 STCharacters/STPhrases 文本，不经过 librime 的
 * native 转换入口：该入口在部分机型上构造 converter 时会抛出 C++ 异常，
 * Java 侧无法捕获，会直接终止进程。
 */
object LabelScript {
    private const val CACHE_LIMIT = 256
    private const val MAX_PHRASE = 8

    private val cache = HashMap<String, String>(64)

    private var charMap: Map<Char, Char>? = null
    private var phraseMap: Map<String, String>? = null
    private var unavailable = false

    /** 测试可注入；为 null 时走内置词表。 */
    var converter: ((String) -> String)? = null

    /** 按当前简繁状态返回应显示的文案；简体模式不转换。 */
    fun display(
        label: String,
        simplified: Boolean,
    ): String = if (simplified) label else toTraditional(label)

    /** 简体文案转繁体；不含汉字或词表不可用时原样返回。 */
    fun toTraditional(label: String): String {
        if (unavailable || label.isEmpty() || !containsHan(label)) return label
        cache[label]?.let { return it }
        val converted =
            try {
                converter?.invoke(label) ?: mapText(label)
            } catch (t: Throwable) {
                unavailable = true
                Timber.w(t, "LabelScript convert failed, fallback to raw labels")
                return label
            }
        if (cache.size >= CACHE_LIMIT) cache.clear()
        cache[label] = converted
        return converted
    }

    /** 后台预加载词表，避免首次绘制时同步读盘。 */
    fun preload() {
        ensureDicts()
    }

    fun clearCache() {
        cache.clear()
    }

    /** 恢复默认状态并清空缓存，供单测隔离用。 */
    fun reset() {
        converter = null
        cache.clear()
        unavailable = false
    }

    private fun mapText(text: String): String {
        val chars = ensureChars() ?: return text
        val phrases = phraseMap
        val builder = StringBuilder(text.length)
        var index = 0
        while (index < text.length) {
            if (phrases != null) {
                var matched = false
                val max = minOf(MAX_PHRASE, text.length - index)
                for (length in max downTo 2) {
                    val replaced = phrases[text.substring(index, index + length)]
                    if (replaced != null) {
                        builder.append(replaced)
                        index += length
                        matched = true
                        break
                    }
                }
                if (matched) continue
            }
            builder.append(chars[text[index]] ?: text[index])
            index++
        }
        return builder.toString()
    }

    private fun ensureChars(): Map<Char, Char>? {
        if (unavailable) return null
        charMap?.let { return it }
        ensureDicts()
        return charMap
    }

    private fun ensureDicts() {
        if (unavailable || charMap != null) return
        synchronized(this) {
            if (unavailable || charMap != null) return
            try {
                val dir = File(DataManager.sharedDataDir, "opencc")
                charMap = loadChars(File(dir, "STCharacters.txt"))
                phraseMap = loadPhrases(File(dir, "STPhrases.txt"))
                if (charMap == null) unavailable = true
            } catch (t: Throwable) {
                unavailable = true
                Timber.w(t, "LabelScript dictionary unavailable, fallback to raw labels")
            }
        }
    }

    private fun loadChars(file: File): Map<Char, Char>? {
        if (!file.isFile) return null
        val map = HashMap<Char, Char>(8192)
        file.bufferedReader().useLines { lines ->
            lines.forEach { line ->
                if (line.isEmpty() || line[0] == '#') return@forEach
                val tab = line.indexOf('\t')
                if (tab != 1) return@forEach
                val traditional = line.substring(tab + 1).substringBefore(' ')
                if (traditional.length == 1 && traditional[0] != line[0]) {
                    map[line[0]] = traditional[0]
                }
            }
        }
        return map.ifEmpty { null }
    }

    private fun loadPhrases(file: File): Map<String, String>? {
        if (!file.isFile) return null
        val map = HashMap<String, String>(16384)
        file.bufferedReader().useLines { lines ->
            lines.forEach { line ->
                if (line.isEmpty() || line[0] == '#') return@forEach
                val tab = line.indexOf('\t')
                if (tab <= 0) return@forEach
                val key = line.substring(0, tab)
                val value = line.substring(tab + 1).substringBefore(' ')
                if (value.isNotEmpty() && key != value) map[key] = value
            }
        }
        return map.ifEmpty { null }
    }

    private fun containsHan(text: String): Boolean =
        text.any { char ->
            val code = char.code
            code in 0x3400..0x4DBF || code in 0x4E00..0x9FFF || code in 0xF900..0xFAFF
        }
}
