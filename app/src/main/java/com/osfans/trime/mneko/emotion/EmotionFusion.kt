/*
 * SPDX-FileCopyrightText: 2025 Mneko contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.osfans.trime.mneko.emotion

import com.osfans.trime.mneko.EmotionModelConfig

/**
 * 模型与规则的融合：模型为主，规则兜底。
 *
 * - 模型概率与间隔同时越过配置阈值时，采用模型给出的 12 类细情绪；
 * - 模型不自信、无特征或未加载时，原样返回规则结果；
 * - 模型给出 neutral 且足够自信时采用模型的 neutral，由提交层追加中性颜文字；
 * - 否定句与转述句不允许模型接管（共享前置层判定），避免模型对否定无感时强行改判。
 */
class EmotionFusion(
    private val model: EmotionModel?,
    private val config: EmotionModelConfig?,
    private val preprocessor: EmotionPreprocessor,
) {
    val usesModel: Boolean get() = model != null && config?.enabled == true

    fun evaluate(
        sentence: String,
        rules: EmotionResult,
    ): EmotionResult {
        val active = model
        val cfg = config
        if (active == null || cfg == null || !cfg.enabled) return rules
        if (preprocessor.isQuoted(sentence) || preprocessor.negatesOnlyEmotion(sentence)) return rules
        val prediction = active.predict(sentence) ?: return rules
        if (prediction.confidence < cfg.minConfidence || prediction.margin < cfg.minMargin) return rules
        return EmotionResult(
            label = prediction.mood.parent,
            mood = prediction.mood,
            intensity = prediction.confidence,
            confidence = prediction.confidence,
            source = EmotionSource.MODEL,
        )
    }
}
