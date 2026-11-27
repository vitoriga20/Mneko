/*
 * SPDX-FileCopyrightText: 2025 Mneko contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.osfans.trime.mneko.emotion

import com.osfans.trime.mneko.EmotionModelConfig

/** 单测用极小模型：真好→happy，烦死→neutral，收到→neutral。 */
object TinyEmotionModel {
    private const val JSON =
        "{\"schema\":1,\"labels\":[\"happy\",\"neutral\",\"angry\"],\"min_n\":2,\"max_n\":2," +
            "\"temperature\":1.0,\"bias\":[0,0,0],\"grams\":[\"真好\",\"烦死\",\"收到\"]," +
            "\"idf\":[1,1,1],\"weights\":[[1,0,0],[0,1,1],[-1,-1,-1]]}"

    fun load(): EmotionModel = EmotionModel.load(JSON.toByteArray()) ?: error("tiny model invalid")

    fun config(enabled: Boolean = true): EmotionModelConfig =
        EmotionModelConfig(
            enabled = enabled,
            asset = "mneko/emotion/tiny.json",
            sha256 = "0".repeat(64),
            minConfidence = 0.45,
            minMargin = 0.2,
        )
}
