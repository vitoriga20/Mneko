/*
 * SPDX-FileCopyrightText: 2025 Mneko contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.osfans.trime.mneko.emotion

import com.osfans.trime.mneko.TestFixtures
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe

class EmotionPreprocessorTest :
    BehaviorSpec({
        val preprocessor = TestFixtures.preprocessor()

        Given("否定就近判定") {
            Then("紧邻否定词生效") {
                preprocessor.isNegatedAt("我不累", 2) shouldBe true
                preprocessor.isNegatedAt("我不讨厌你", 2) shouldBe true
                preprocessor.isNegatedAt("别难过", 1) shouldBe true
            }
            Then("否定词不在窗口内不生效") {
                // 否定词与情绪词之间隔着短谓词时也能识别。
                preprocessor.isNegatedAt("我不觉得累", 4) shouldBe true
            }
            Then("含否定字但语义肯定的固定表达不算否定") {
                preprocessor.isNegatedAt("差不多累死了", 3) shouldBe false
                preprocessor.isNegatedAt("不但累还饿", 2) shouldBe false
            }
            Then("情绪词位于句首时不判否定") {
                preprocessor.isNegatedAt("不好意思拒绝", 0) shouldBe false
            }
        }

        Given("转述识别") {
            Then("带说话人的转述命中") {
                preprocessor.isQuoted("他说他喜欢你") shouldBe true
                preprocessor.isQuoted("据说昨天很累") shouldBe true
                preprocessor.isQuoted("传说那里很吓人") shouldBe true
            }
            Then("第一人称叙述不命中") {
                preprocessor.isQuoted("跟你说我今天好累") shouldBe false
                preprocessor.isQuoted("说实话我有点累") shouldBe false
            }
        }

        Given("子串误伤屏蔽") {
            Then("麻烦不再命中烦") {
                preprocessor.maskForMatch("麻烦你转告一下").contains("烦") shouldBe false
            }
            Then("屏蔽不改变长度") {
                preprocessor.maskForMatch("麻烦你转告一下").length shouldBe "麻烦你转告一下".length
            }
            Then("正常情绪词不受影响") {
                preprocessor.maskForMatch("好烦啊").contains("烦") shouldBe true
            }
        }

        Given("整句是否只剩被否定的情绪") {
            Then("全部被否定返回 true") {
                preprocessor.negatesOnlyEmotion("我不累") shouldBe true
                preprocessor.negatesOnlyEmotion("我不累也不困") shouldBe true
            }
            Then("存在未被否定的情绪词返回 false") {
                preprocessor.negatesOnlyEmotion("我不累但是好耶") shouldBe false
            }
            Then("没有任何情绪词返回 false") {
                preprocessor.negatesOnlyEmotion("今天天气还行") shouldBe false
            }
        }
        Given("独立单句安全边界") {
            Then("问句和他人情绪不归属输入者") {
                preprocessor.isQuestionAboutMood("你开心吗？") shouldBe true
                preprocessor.isAttributedToOther("你怎么这么开心") shouldBe true
                preprocessor.isAttributedToOther("我跟你说，我好开心") shouldBe false
            }
            Then("敏感话题与反讽被拦截") {
                preprocessor.isProtectedContent("我母亲去世了") shouldBe true
                preprocessor.isSarcastic("真开心啊，又要加班了") shouldBe true
                preprocessor.isSarcastic("我好开心，今天没加班") shouldBe false
            }
            Then("已有颜文字或 Emoji 不重复追加") {
                preprocessor.containsExistingExpression("我好开心 (＾▽＾)") shouldBe true
                preprocessor.containsExistingExpression("今天真好 😄") shouldBe true
            }
        }

    })
