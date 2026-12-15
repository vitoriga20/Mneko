/*
 * SPDX-FileCopyrightText: 2025 Mneko contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.osfans.trime.mneko

import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe

class TextInjectorTest :
    BehaviorSpec({
        val config = TestFixtures.config()

        Given("before_terminal 正常路径") {
            Then("标点保留在颜文字之后") {
                val sink = FakeTextSink("今天好累。")
                val injector = TextInjector()
                val outcome =
                    injector.inject(sink, "。", "喵 (－_－) zzZ", config.separator, InsertMode.BEFORE_TERMINAL, config.maxScanChars)
                outcome.result shouldBe InjectResult.APPLIED
                sink.snapshot() shouldBe "今天好累喵 (－_－) zzZ。"
            }
        }

        Given("deleteSurroundingText 无效") {
            Then("保留原标点，不发起删除") {
                val sink = FakeTextSink("今天好累。").apply { ignoreDeletesOnce = true }
                val injector = TextInjector()
                val outcome =
                    injector.inject(sink, "。", "喵 (－_－) zzZ", config.separator, InsertMode.BEFORE_TERMINAL, config.maxScanChars)
                outcome.result shouldBe InjectResult.APPLIED
                outcome.insertedSuffix shouldBe "喵 (－_－) zzZ"
                sink.deletes shouldBe 0
                sink.snapshot() shouldBe "今天好累喵 (－_－) zzZ。"
            }
        }

        Given("输入框长度受限") {
            Then("回滚已插入内容并放弃") {
                val sink = FakeTextSink("今天好累。").apply { maxTextLength = cursor + 3 }
                val injector = TextInjector()
                val outcome =
                    injector.inject(sink, "。", "喵 (－_－) zzZ", config.separator, InsertMode.BEFORE_TERMINAL, config.maxScanChars)
                outcome.result shouldBe InjectResult.ABORTED
                sink.snapshot() shouldBe "今天好累。"
            }
        }

        Given("after_terminal") {
            Then("在标点后补分隔符与喵") {
                val sink = FakeTextSink("今天好累。")
                val injector = TextInjector()
                val outcome =
                    injector.inject(sink, "。", "喵", config.separator, InsertMode.AFTER_TERMINAL, config.maxScanChars)
                outcome.result shouldBe InjectResult.APPLIED
                sink.snapshot() shouldBe "今天好累。 喵"
            }
        }

        Given("光标位于句中且无句末标点") {
            Then("不额外补分隔符") {
                val sink = FakeTextSink("今天好累明天早起。", cursorIndex = 4)
                val injector = TextInjector()
                val outcome =
                    injector.inject(sink, "", "喵 (－_－) zzZ", config.separator, InsertMode.BEFORE_TERMINAL, config.maxScanChars)
                outcome.result shouldBe InjectResult.APPLIED
                sink.snapshot() shouldBe "今天好累喵 (－_－) zzZ明天早起。"
            }
        }
    })
