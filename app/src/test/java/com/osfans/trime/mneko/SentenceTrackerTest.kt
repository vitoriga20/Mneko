/*
 * SPDX-FileCopyrightText: 2025 Mneko contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.osfans.trime.mneko

import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe

class SentenceTrackerTest :
    BehaviorSpec({
        val config = TestFixtures.config()

        fun tracker() =
            SentenceTracker(
                config.terminalChars,
                config.terminalMaxChars,
                config.maxScanChars,
                config.meowToken,
            )

        Given("句子提取") {
            Then("剥离单个句末标点") {
                val result = tracker().extract("今天的会议真的好长。")
                result?.sentence shouldBe "今天的会议真的好长"
                result?.terminal shouldBe "。"
            }
            Then("保留连续的感叹号串") {
                val result = tracker().extract("真的好耶！！！")
                result?.sentence shouldBe "真的好耶"
                result?.terminal shouldBe "！！！"
            }
            Then("省略号整体进入 terminal") {
                val result = tracker().extract("这样啊……")
                result?.terminal shouldBe "……"
            }
            Then("无标点时 terminal 为空") {
                val result = tracker().extract("今天好累")
                result?.sentence shouldBe "今天好累"
                result?.terminal shouldBe ""
            }
            Then("换行截断句子") {
                val result = tracker().extract("第一句。第二句")
                result?.sentence shouldBe "第二句"
            }
            Then("超出 terminal_max_chars 的标点归入句子") {
                val result = tracker().extract("哈！！！！！")
                result?.terminal shouldBe "！！！！"
                result?.sentence shouldBe "哈！"
            }
            Then("null 文本返回 null") {
                tracker().extract(null) shouldBe null
            }
        }

        Given("自插入后缀剥离") {
            Then("归一化前先剥离本次注入的后缀") {
                val t = tracker()
                t.reset(1L)
                val key = t.keyOf(1L, "今天好累")
                t.markApplied(key, "喵 (－_－) zzZ")
                t.normalize("今天好累喵 (－_－) zzZ") shouldBe "今天好累"
                t.keyOf(1L, t.normalize("今天好累喵 (－_－) zzZ")) shouldBe key
            }
            Then("已含喵判定兼容全半角") {
                tracker().endsWithMeow("今天好累喵") shouldBe true
            }
            Then("reset 后仍保留后缀用于跨字段幂等") {
                val t = tracker()
                t.reset(1L)
                t.markApplied(t.keyOf(1L, "今天好累"), "喵 (－_－) zzZ")
                t.reset(2L)
                t.normalize("今天好累喵 (－_－) zzZ") shouldBe "今天好累"
            }
        }
    })
