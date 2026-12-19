/*
 * SPDX-FileCopyrightText: 2025 Mneko contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.osfans.trime.mneko.emotion

import com.osfans.trime.mneko.TestFixtures
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.doubles.shouldBeGreaterThan
import io.kotest.matchers.doubles.shouldBeLessThan
import io.kotest.matchers.shouldBe

class EmotionEngineTest :
    BehaviorSpec({
        val engine = EmotionEngine(TestFixtures.config().emotion)

        Given("场景词 + 程度副词") {
            val result = engine.evaluate("今天的会议真的好长", "。")
            Then("判定为 tired 且置信度越过颜文字阈值") {
                result.label shouldBe Emotion.TIRED
                result.confidence shouldBeGreaterThan 0.6
                result.confidence shouldBeLessThan 0.7
                result.intensity shouldBe 1.0
            }
        }

        Given("情绪词 + 感叹号") {
            Then("判定为 happy") {
                val result = engine.evaluate("真的好耶", "！！！")
                result.label shouldBe Emotion.HAPPY
                result.confidence shouldBeGreaterThan 0.6
            }
        }

        Given("撒娇词 + 波浪号") {
            Then("判定为 cute") {
                val result = engine.evaluate("我要抱抱好不好嘛", "～")
                result.label shouldBe Emotion.CUTE
                result.confidence shouldBeGreaterThan 0.6
            }
        }

        Given("单情绪词") {
            Then("判定为 angry 且置信度约 0.63") {
                val result = engine.evaluate("烦死了", "。")
                result.label shouldBe Emotion.ANGRY
                result.confidence shouldBeGreaterThan 0.6
                result.confidence shouldBeLessThan 0.7
            }
        }

        Given("没有任何情绪特征") {
            Then("返回 neutral 且置信度为 0") {
                val result = engine.evaluate("随便写点什么", "。")
                result.label shouldBe Emotion.NEUTRAL
                result.confidence shouldBe 0.0
            }
        }

        Given("细分类词典") {
            Then("喜欢你 -> cute/love") {
                val result = engine.evaluate("我真的很喜欢你", "。")
                result.label shouldBe Emotion.CUTE
                result.mood shouldBe Mood.LOVE
            }
            Then("害羞 -> cute/shy") {
                val result = engine.evaluate("人家有点害羞", "。")
                result.label shouldBe Emotion.CUTE
                result.mood shouldBe Mood.SHY
            }
            Then("害怕 -> sad/fear") {
                val result = engine.evaluate("我一个人好害怕", "。")
                result.label shouldBe Emotion.SAD
                result.mood shouldBe Mood.FEAR
            }
            Then("好痛 -> sad/pain") {
                val result = engine.evaluate("头好痛", "。")
                result.label shouldBe Emotion.SAD
                result.mood shouldBe Mood.PAIN
            }
            Then("心情不错 -> happy 且越过阈值") {
                val result = engine.evaluate("今天心情不错", "。")
                result.label shouldBe Emotion.HAPPY
                result.mood shouldBe Mood.HAPPY
                result.confidence shouldBeGreaterThan 0.6
            }
            Then("连续加班 -> tired 且越过阈值") {
                val result = engine.evaluate("连续加班三天了", "。")
                result.label shouldBe Emotion.TIRED
                result.mood shouldBe Mood.TIRED
                result.confidence shouldBeGreaterThan 0.6
            }
        }

        Given("长句衰减") {
            Then("置信度乘以长句系数") {
                val long = "烦" + "今天天气其实还算不错然后我们继续说说别的".repeat(2)
                val result = engine.evaluate(long, "。")
                result.label shouldBe Emotion.ANGRY
                result.confidence shouldBeLessThan 0.6
            }
        }

        Given("否定作用域") {
            Then("情绪词被就近否定时判中性") {
                engine.evaluate("我不累", "。").label shouldBe Emotion.NEUTRAL
                engine.evaluate("我不讨厌你", "。").label shouldBe Emotion.NEUTRAL
                engine.evaluate("我不害怕", "。").label shouldBe Emotion.NEUTRAL
                engine.evaluate("不想见你", "。").label shouldBe Emotion.NEUTRAL
            }
            Then("含否定字的肯定表达不被误伤") {
                engine.evaluate("差不多累死了", "。").label shouldBe Emotion.TIRED
                engine.evaluate("不好意思", "。").mood shouldBe Mood.SHY
            }
        }

        Given("负分不跨细类抵消") {
            Then("被否定的 shy 不吃掉同粗类的 love") {
                val result = engine.evaluate("才不害羞呢我真的好爱你", "。")
                result.label shouldBe Emotion.CUTE
                result.mood shouldBe Mood.LOVE
            }
        }

        Given("转述句") {
            Then("情绪属于别人时判中性") {
                engine.evaluate("他说他喜欢你", "。").label shouldBe Emotion.NEUTRAL
                engine.evaluate("领导说我太累了", "。").label shouldBe Emotion.NEUTRAL
            }
        }

        Given("子串误伤") {
            Then("麻烦不当作烦") {
                engine.evaluate("麻烦你转告一下", "。").label shouldBe Emotion.NEUTRAL
            }
        }
        Given("当前句独立语义识别") {
            Then("常用开心表达不依赖上一句") {
                val result = engine.evaluate("我好开心啊", "")
                result.label shouldBe Emotion.HAPPY
                result.confidence shouldBeGreaterThan 0.6
            }
            Then("录取报喜和完成项目后的爽快感识别为开心") {
                val offer = engine.evaluate("我拿到录取通知了，开心", "！")
                offer.label shouldBe Emotion.HAPPY
                offer.mood shouldBe Mood.HAPPY
                offer.confidence shouldBeGreaterThan 0.6

                val project = engine.evaluate("终于把项目做完了，太爽了", "")
                project.label shouldBe Emotion.HAPPY
                project.mood shouldBe Mood.HAPPY
                project.confidence shouldBeGreaterThan 0.6
            }
            Then("晒死我了更接近无奈而不是开心") {
                val result = engine.evaluate("今天太阳好大，要晒死我了", "")
                result.label shouldBe Emotion.SPEECHLESS
                result.confidence shouldBeGreaterThan 0.6
            }
            Then("抽卡出金识别为惊喜") {
                val result = engine.evaluate("卧槽，我十连出金了", "")
                result.label shouldBe Emotion.SURPRISED
                result.confidence shouldBeGreaterThan 0.6
            }
            Then("没有明确情绪、问句、敏感内容和反讽不制造情绪") {
                engine.evaluate("我今天过生日", "").label shouldBe Emotion.NEUTRAL
                engine.evaluate("你开心吗？", "？").label shouldBe Emotion.NEUTRAL
                engine.evaluate("我母亲去世了", "").label shouldBe Emotion.NEUTRAL
                engine.evaluate("真开心啊，又要加班了", "").label shouldBe Emotion.NEUTRAL
            }
            Then("否定开心被识别为不开心") {
                engine.evaluate("我不开心", "").label shouldBe Emotion.SAD
            }
        }

    })
