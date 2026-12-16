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

        Given("撤销必须核实实际内容") {
            fun attempt(sink: CommitSink) =
                TextInjector().inject(sink, "。", "喵 (好)", " ", InsertMode.BEFORE_TERMINAL, 8)

            Then("长文本、非末尾光标和删除返回 false 时仅移除本轮片段") {
                val raw = "上文".repeat(12) + "。下文"
                val caret = raw.length - 2
                val editor = FakeTextSink(raw, caret).apply { maxTextLength = raw.length + 2 }
                val sink = object : CommitSink by editor {
                    override fun deleteSurroundingText(beforeLength: Int) = false
                }
                attempt(sink).result shouldBe InjectResult.ABORTED
                editor.snapshot() shouldBe raw
                editor.cursor shouldBe caret
                editor.rangeClears shouldBe 1
            }

            Then("删除返回失败但文字已撤回，无需再次处理") {
                val editor = FakeTextSink("好。").apply { maxTextLength = 4 }
                val sink = object : CommitSink by editor {
                    override fun deleteSurroundingText(beforeLength: Int): Boolean {
                        editor.deleteSurroundingText(beforeLength)
                        return false
                    }
                }
                attempt(sink).result shouldBe InjectResult.ABORTED
                editor.snapshot() shouldBe "好。"
                editor.cursor shouldBe 2
                editor.rangeClears shouldBe 0
            }

            Then("删除只执行一部分、等长替换或读取失效均不再改写") {
                for (change in 0..2) {
                    val editor = FakeTextSink("好。").apply { maxTextLength = 4 }
                    val sink = object : CommitSink by editor {
                        override fun deleteSurroundingText(beforeLength: Int): Boolean {
                            when (change) {
                                0 -> editor.deleteSurroundingText(1)
                                1 -> editor.text[1] = '新'
                                2 -> editor.unreadable = true
                            }
                            return true
                        }
                    }
                    attempt(sink).result shouldBe InjectResult.UNCERTAIN
                    editor.rangeClears shouldBe 0
                    editor.writes shouldBe 1
                    editor.snapshot() shouldBe listOf("好喵。", "好新 。", "好喵 。")[change]
                }
            }

            Then("无标点和标点后追加也能精确清除") {
                for (mark in listOf("", "。")) {
                    val editor = FakeTextSink("好" + mark).apply {
                        maxTextLength = text.length + 2
                        ignoreDeletes = true
                    }
                    val result = TextInjector().inject(editor, mark, "喵 (好)", " ", InsertMode.AFTER_TERMINAL, 8)
                    result.result shouldBe InjectResult.ABORTED
                    editor.snapshot() shouldBe "好" + mark
                    editor.cursor shouldBe 1 + mark.length
                    editor.rangeClears shouldBe 1
                }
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
