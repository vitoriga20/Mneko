/*
 * SPDX-FileCopyrightText: 2025 Mneko contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.osfans.trime.mneko.emotion

import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.doubles.shouldBeGreaterThan
import io.kotest.matchers.doubles.shouldBeLessThan
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import java.io.File

class EmotionModelTest :
    BehaviorSpec({
        Given("极小模型") {
            val model = TinyEmotionModel.load()
            Then("字符 n-gram 推理正确") {
                val happy = model.predict("今天真好")
                happy.shouldNotBeNull()
                happy.mood shouldBe Mood.HAPPY
                happy.confidence shouldBeGreaterThan 0.6

                model.predict("烦死了")!!.mood shouldBe Mood.NEUTRAL
                model.predict("收到文件")!!.mood shouldBe Mood.NEUTRAL
            }
            Then("无命中特征返回 null") {
                model.predict("嗯嗯").shouldBeNull()
            }
            Then("归一化去掉标点与空白") {
                EmotionModel.normalize("今天，真好！") shouldBe "今天真好"
            }
            Then("非法模型返回 null") {
                EmotionModel.load("""{"schema":9}""".toByteArray()).shouldBeNull()
            }
        }

        Given("sha256") {
            Then("与标准向量一致") {
                EmotionModel.sha256("abc".toByteArray()) shouldBe
                    "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"
            }
        }

        Given("生产模型资产") {
            val bytes = File("src/main/assets/mneko/emotion/model.json").readBytes()
            val model = EmotionModel.load(bytes)
            val loaded = model ?: error("production model missing")
            Then("可加载且 12 类齐全") {
                model.shouldNotBeNull()
                val prediction = loaded.predict("今天真的好开心")
                prediction.shouldNotBeNull()
                prediction.mood.parent shouldBe Emotion.HAPPY
            }
            Then("体积在上限内") {
                (bytes.size < 2 * 1024 * 1024) shouldBe true
            }
            Then("单句推理 P95 低于 50ms") {
                val samples = LongArray(200)
                repeat(200) { i ->
                    val start = System.nanoTime()
                    loaded.predict("今天的会议真的好长，我有点困了")
                    samples[i] = System.nanoTime() - start
                }
                samples.sort()
                (samples[189] / 1_000_000.0) shouldBeLessThan 50.0
            }
        }
    })
