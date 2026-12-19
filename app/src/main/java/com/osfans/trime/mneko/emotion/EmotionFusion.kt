/*
 * SPDX-FileCopyrightText: 2025 Mneko contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.osfans.trime.mneko.emotion

import com.osfans.trime.mneko.EmotionModelConfig

/** 模型补充规则未覆盖的单句；高置信规则优先于冲突模型。 */
class EmotionFusion(
    private val model: EmotionModel?,
    private val config: EmotionModelConfig?,
    private val preprocessor: EmotionPreprocessor,
    private val neutralMaxConfidence: Double,
    private val rulesOverrideConfidence: Double,
) {
    val usesModel: Boolean get() = model != null && config?.enabled == true

    fun evaluate(sentence: String, rules: EmotionResult): EmotionResult {
        val active = model
        val cfg = config
        if (preprocessor.shouldSuppressAutoAppend(sentence)) {
            return EmotionResult(Emotion.NEUTRAL, 0.0, 0.0)
        }
        if (active == null || cfg == null || !cfg.enabled) return rules
        val prediction = active.predict(sentence) ?: return rules
        if (prediction.confidence < cfg.minConfidence || prediction.margin < cfg.minMargin) return rules

        val rulesAreStrong =
            rules.label != Emotion.NEUTRAL && rules.confidence >= rulesOverrideConfidence
        if (rulesAreStrong && (prediction.mood.isNeutral || prediction.mood.parent != rules.label)) {
            return rules
        }
        if (prediction.mood.isNeutral) {
            return if (prediction.confidence >= neutralMaxConfidence) {
                EmotionResult(Emotion.NEUTRAL, Mood.NEUTRAL, prediction.confidence, prediction.confidence, EmotionSource.MODEL)
            } else {
                rules
            }
        }
        if (prediction.confidence < rulesOverrideConfidence) return rules

        return EmotionResult(
            label = prediction.mood.parent,
            mood = prediction.mood,
            intensity = prediction.confidence,
            confidence = prediction.confidence,
            source = EmotionSource.MODEL,
        )
    }
}
