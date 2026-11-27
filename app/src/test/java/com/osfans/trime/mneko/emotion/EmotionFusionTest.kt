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
        val preprocessor = TestFixtures.preprocessor()
        val fusion = EmotionFusion(model, TinyEmotionModel.config(), preprocessor)
        val rules = EmotionResult(Emotion.ANGRY, 1.0, 0.63)

        Given("模型自信") {
            Then("模型细分类覆盖规则") {
                val result = fusion.evaluate("今天真好", rules)
                result.label shouldBe Emotion.HAPPY
                result.mood shouldBe Mood.HAPPY
                result.source shouldBe EmotionSource.MODEL
            }
            Then("模型判 neutral 时抑制颜文字") {
                val result = fusion.evaluate("烦死了", rules)
                result.label shouldBe Emotion.NEUTRAL
                result.mood shouldBe Mood.NEUTRAL
                result.source shouldBe EmotionSource.MODEL
            }
        }

        Given("模型不自信") {
            Then("间隔不足时回退规则") {
                val balanced = fusion.evaluate("真好烦死", rules)
                balanced shouldBe rules
            }
            Then("无特征时回退规则") {
                fusion.evaluate("嗯嗯", rules) shouldBe rules
            }
        }

        Given("共享前置层拦截模型") {
            Then("转述句不允许模型接管") {
                fusion.evaluate("他说真好", rules) shouldBe rules
            }
            Then("否定句不允许模型接管") {
                val shyModel =
                    EmotionModel.load(
                        (
                            "{\"schema\":1,\"labels\":[\"shy\",\"neutral\"],\"min_n\":2,\"max_n\":2," +
                                "\"temperature\":1.0,\"bias\":[0,0],\"grams\":[\"害羞\"],\"idf\":[1]," +
                                "\"weights\":[[1],[0]]}"
                        ).toByteArray(),
                    ) ?: error("inline model invalid")
                val gated = EmotionFusion(shyModel, TinyEmotionModel.config(), preprocessor)
                gated.evaluate("不害羞", rules) shouldBe rules
                gated.evaluate("害羞", rules).mood shouldBe Mood.SHY
            }
        }

        Given("模型未启用") {
            Then("未加载时回退规则") {
                EmotionFusion(null, null, preprocessor).evaluate("今天真好", rules) shouldBe rules
            }
            Then("关闭时回退规则") {
                EmotionFusion(model, TinyEmotionModel.config(enabled = false), preprocessor)
                    .evaluate("今天真好", rules) shouldBe rules
            }
        }
    })
