/*
 * SPDX-FileCopyrightText: 2025 Mneko contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.osfans.trime.mneko.emotion

import com.osfans.trime.mneko.TestFixtures
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe

class EmotionFusionTest :
    BehaviorSpec({
        val model = TinyEmotionModel.load()
        val emotionConfig = TestFixtures.config().emotion
        val preprocessor = TestFixtures.preprocessor()
        val fusion =
            EmotionFusion(
                model,
                TinyEmotionModel.config(),
                preprocessor,
                emotionConfig.neutralMaxConfidence,
                emotionConfig.kaomojiMinConfidence,
            )
        val strongRules = EmotionResult(Emotion.ANGRY, 1.0, 0.63)
        val neutralRules = EmotionResult(Emotion.NEUTRAL, 0.0, 0.0)

        Given("模型自信") {
            Then("规则没有语义证据时模型可以补充细分类") {
                val result = fusion.evaluate("今天真好", neutralRules)
                result.label shouldBe Emotion.HAPPY
                result.mood shouldBe Mood.HAPPY
                result.source shouldBe EmotionSource.MODEL
            }
            Then("模型 neutral 不得覆盖高置信规则") {
                val result = fusion.evaluate("烦死了", strongRules)
                result.label shouldBe Emotion.ANGRY
                result.mood shouldBe Mood.ANGRY
                result.source shouldBe EmotionSource.RULES
            }
        }

        Given("模型不自信") {
            Then("间隔不足时回退规则") {
                fusion.evaluate("真好烦死", strongRules) shouldBe strongRules
            }
            Then("无模型特征时回退规则") {
                fusion.evaluate("嗯嗯", strongRules) shouldBe strongRules
            }
        }

        Given("安全前置层") {
            Then("转述、否定、问句和敏感内容阻止模型接管") {
                fusion.evaluate("他说真好", strongRules).label shouldBe Emotion.NEUTRAL
                fusion.evaluate("不害羞", strongRules).label shouldBe Emotion.NEUTRAL
                fusion.evaluate("你开心吗？", strongRules).label shouldBe Emotion.NEUTRAL
                fusion.evaluate("我母亲去世了", strongRules).label shouldBe Emotion.NEUTRAL
            }
        }

        Given("模型未启用") {
            Then("未加载或关闭时只使用规则") {
                EmotionFusion(
                    null,
                    null,
                    preprocessor,
                    emotionConfig.neutralMaxConfidence,
                    emotionConfig.kaomojiMinConfidence,
                ).evaluate("今天真好", strongRules) shouldBe strongRules
                EmotionFusion(
                    model,
                    TinyEmotionModel.config(enabled = false),
                    preprocessor,
                    emotionConfig.neutralMaxConfidence,
                    emotionConfig.kaomojiMinConfidence,
                ).evaluate("今天真好", strongRules) shouldBe strongRules
            }
        }
    })
