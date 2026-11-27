/*
 * SPDX-FileCopyrightText: 2025 Mneko contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.osfans.trime.mneko

import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe

class VoiceTextTest :
    BehaviorSpec({
        Given("识别结果的分词空格") {
            Then("中文词之间的空格全部删除") {
                VoiceText.compact("今天 好累 呀") shouldBe "今天好累呀"
            }
            Then("中文与标点之间的空格删除") {
                VoiceText.compact("今天 好累 呀 。") shouldBe "今天好累呀。"
            }
            Then("多个连续空格合并删除") {
                VoiceText.compact("我  今天   好累") shouldBe "我今天好累"
            }
        }

        Given("中英混排") {
            Then("英文单词之间的空格保留一个") {
                VoiceText.compact("hello  world") shouldBe "hello world"
            }
            Then("中文与英文相邻的空格删除") {
                VoiceText.compact("我 用 Python 写 代码") shouldBe "我用Python写代码"
            }
        }

        Given("首尾空白") {
            Then("去掉首尾空格") {
                VoiceText.compact("  今天好累  ") shouldBe "今天好累"
            }
        }
    })
