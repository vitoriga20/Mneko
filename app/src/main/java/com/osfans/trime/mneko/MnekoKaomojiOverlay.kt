/*
 * SPDX-FileCopyrightText: 2025 Mneko contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.osfans.trime.mneko

import com.osfans.trime.mneko.emotion.Mood
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** 自定义颜文字的容量上限，来源是配置里的 `kaomoji_user`，避免代码内出现第二份数值。 */
data class KaomojiEditLimits(
    val maxPerMood: Int,
    val maxTotal: Int,
    val maxHidden: Int,
)

/** 编辑失败原因，界面据此给出具体提示而不是笼统的“保存失败”。 */
enum class KaomojiEditError {
    BLANK,
    TOO_LONG,
    EMOJI,
    DUPLICATE,
    LIMIT,
}

/** 一次编辑的结果：失败时 [overlay] 原样返回，调用方只需检查 [error]。 */
data class KaomojiEditOutcome(
    val overlay: MnekoKaomojiOverlay,
    val error: KaomojiEditError? = null,
) {
    val isSuccess: Boolean get() = error == null
}

/**
 * 用户在应用内对颜文字库的改动：自己添加的条目与对内置条目的禁用清单。
 *
 * 只承载覆盖值，未改动的情绪不落任何键；纯数据操作便于单元测试，
 * 持久化与 Android 平台相关的部分交给 [com.osfans.trime.data.prefs.MnekoKaomojiStore]。
 */
@Serializable
data class MnekoKaomojiOverlay(
    /** 情绪 → 自己添加的条目，key 与 [Mood.configName] 一致。 */
    val mine: Map<String, List<String>> = emptyMap(),
    /** 被禁用的内置条目原文，精选与材料库共用同一份。 */
    val hidden: Set<String> = emptySet(),
) {
    fun mineOf(mood: Mood): List<String> = mine[mood.configName].orEmpty()

    fun isHidden(text: String): Boolean = text in hidden

    val mineCount: Int get() = mine.values.sumOf { it.size }

    /**
     * 添加一条自己的颜文字，走与内置资产相同的长度与 Emoji 红线。
     *
     * 若该条目前被禁用，视为“重新启用”而不是重复添加，避免用户困惑。
     */
    fun add(
        mood: Mood,
        raw: String,
        limits: KaomojiEditLimits,
    ): KaomojiEditOutcome {
        val text = raw.trim()
        if (text.isEmpty()) return KaomojiEditOutcome(this, KaomojiEditError.BLANK)
        if (text.codePointCount(0, text.length) > KaomojiRules.MAX_CODE_POINTS) {
            return KaomojiEditOutcome(this, KaomojiEditError.TOO_LONG)
        }
        if (KaomojiRules.containsEmoji(text)) return KaomojiEditOutcome(this, KaomojiEditError.EMOJI)

        val current = mineOf(mood)
        if (text in current) return KaomojiEditOutcome(this, KaomojiEditError.DUPLICATE)
        if (current.size >= limits.maxPerMood || mineCount >= limits.maxTotal) {
            return KaomojiEditOutcome(this, KaomojiEditError.LIMIT)
        }
        return KaomojiEditOutcome(
            copy(
                mine = mine + (mood.configName to current + text),
                hidden = hidden - text,
            ),
        )
    }

    /** 删除自己添加的一条；删除后该情绪没有条目时一并移除键，保持存储干净。 */
    fun remove(
        mood: Mood,
        text: String,
    ): MnekoKaomojiOverlay {
        val current = mineOf(mood)
        if (text !in current) return this
        val updated = current - text
        return if (updated.isEmpty()) copy(mine = mine - mood.configName) else copy(mine = mine + (mood.configName to updated))
    }

    /** 禁用一个内置条目，之后抽取时不再出现。 */
    fun hide(
        text: String,
        limits: KaomojiEditLimits,
    ): KaomojiEditOutcome {
        // 已经禁用过的不再消耗容量，避免重复操作撞上限
        if (text in hidden) return KaomojiEditOutcome(this)
        if (hidden.size >= limits.maxHidden) return KaomojiEditOutcome(this, KaomojiEditError.LIMIT)
        return KaomojiEditOutcome(copy(hidden = hidden + text))
    }

    fun unhide(text: String): MnekoKaomojiOverlay = if (text in hidden) copy(hidden = hidden - text) else this

    fun clearMine(): MnekoKaomojiOverlay = copy(mine = emptyMap())

    fun clearHidden(): MnekoKaomojiOverlay = copy(hidden = emptySet())

    companion object {
        val EMPTY: MnekoKaomojiOverlay = MnekoKaomojiOverlay()
    }
}

/** 覆盖层的 JSON 编解码：解析失败一律回退空覆盖，坏数据不影响输入法可用。 */
object MnekoKaomojiCodec {
    private val json =
        Json {
            ignoreUnknownKeys = true
            isLenient = false
        }

    fun encode(overlay: MnekoKaomojiOverlay): String = json.encodeToString(MnekoKaomojiOverlay.serializer(), overlay)

    fun decode(text: String?): MnekoKaomojiOverlay {
        if (text.isNullOrBlank()) return MnekoKaomojiOverlay.EMPTY
        return try {
            json.decodeFromString(MnekoKaomojiOverlay.serializer(), text)
        } catch (_: Throwable) {
            MnekoKaomojiOverlay.EMPTY
        }
    }
}
