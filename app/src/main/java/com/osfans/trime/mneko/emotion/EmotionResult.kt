/*
 * SPDX-FileCopyrightText: 2025 Mneko contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.osfans.trime.mneko.emotion

/** 判定来源：模型主导时不再套用规则置信度门槛（模型阈值已在融合层校验）。 */
enum class EmotionSource {
    RULES,
    MODEL,
}

/**
 * 情绪判定结果。
 *
 * [label] 为 8 类粗情绪，用于阈值与兼容旧逻辑；[mood] 为 12 类细情绪，用于精准选取颜文字。
 * [confidence] 是粗情绪层的置信度；模型主导时由模型概率给出。
 */
data class EmotionResult(
    val label: Emotion,
    val mood: Mood,
    val intensity: Double,
    val confidence: Double,
    val source: EmotionSource = EmotionSource.RULES,
) {
    constructor(
        label: Emotion,
        intensity: Double,
        confidence: Double,
    ) : this(
        label = label,
        mood = Mood.fromConfig(label.configName) ?: Mood.NEUTRAL,
        intensity = intensity,
        confidence = confidence,
    )

    fun withMood(mood: Mood): EmotionResult = copy(label = mood.parent, mood = mood)
}
