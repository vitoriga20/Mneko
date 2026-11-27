/*
 * SPDX-FileCopyrightText: 2025 Mneko contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.osfans.trime.mneko.emotion

/**
 * 细粒度情绪：与内置颜文字材料库的 12 个分类一一对应。
 *
 * [parent] 指向 8 类粗情绪，阈值、强度与旧配置仍按粗情绪聚合；
 * 细类只用于颜文字选取，材料库缺失时自动回退到 [parent] 的变体。
 */
enum class Mood(
    val configName: String,
    val parent: Emotion,
) {
    HAPPY("happy", Emotion.HAPPY),
    CUTE("cute", Emotion.CUTE),
    LOVE("love", Emotion.CUTE),
    SHY("shy", Emotion.CUTE),
    ANGRY("angry", Emotion.ANGRY),
    SAD("sad", Emotion.SAD),
    FEAR("fear", Emotion.SAD),
    PAIN("pain", Emotion.SAD),
    TIRED("tired", Emotion.TIRED),
    SPEECHLESS("speechless", Emotion.SPEECHLESS),
    SURPRISED("surprised", Emotion.SURPRISED),
    NEUTRAL("neutral", Emotion.NEUTRAL),
    ;

    val isNeutral: Boolean get() = this == NEUTRAL

    companion object {
        /** 颜文字配置与材料库的固定顺序。 */
        val kaomojiOrder: List<Mood> = entries

        fun fromConfig(name: String): Mood? = entries.firstOrNull { it.configName == name }
    }
}
