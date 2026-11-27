/*
 * SPDX-FileCopyrightText: 2025 Mneko contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.osfans.trime.mneko

import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe

class VoiceReturnTest :
    BehaviorSpec({
        val terminals = TestFixtures.config().terminalChars

        Given("外部语音回填判定") {
            Then("上次为空且新句以句号收尾 -> 追加") {
                VoiceReturn.shouldAppend("", "今天好累啊。", terminals) shouldBe true
            }
            Then("在旧内容后追加整句 -> 追加") {
                VoiceReturn.shouldAppend("你好，", "你好，今天好累啊。", terminals) shouldBe true
            }
            Then("文本未变化 -> 不追加") {
                VoiceReturn.shouldAppend("今天好累啊。", "今天好累啊。", terminals) shouldBe false
            }
            Then("只删除未新增 -> 不追加") {
                VoiceReturn.shouldAppend("今天好累啊。", "今天好累", terminals) shouldBe false
            }
            Then("旧内容被改写 -> 不追加") {
                VoiceReturn.shouldAppend("你好", "大家好，今天好累啊。", terminals) shouldBe false
            }
            Then("新句没有句末标点 -> 不追加") {
                VoiceReturn.shouldAppend("", "今天好累啊", terminals) shouldBe false
            }
            Then("缺少上次文本 -> 不追加") {
                VoiceReturn.shouldAppend(null, "今天好累啊。", terminals) shouldBe false
            }
        }
    })
