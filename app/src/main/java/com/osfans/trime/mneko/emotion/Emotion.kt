/*
 * SPDX-FileCopyrightText: 2025 Mneko contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.osfans.trime.mneko.emotion

/** 固定 8 个情绪；新增需同时改配置与映射表。 */
enum class Emotion(
    val configName: String,
) {
    HAPPY("happy"),
    CUTE("cute"),
    ANGRY("angry"),
    SAD("sad"),
    TIRED("tired"),
    SPEECHLESS("speechless"),
    SURPRISED("surprised"),
    NEUTRAL("neutral"),
    ;

    companion object {
        fun fromConfig(name: String): Emotion? = entries.firstOrNull { it.configName == name }
    }
}
