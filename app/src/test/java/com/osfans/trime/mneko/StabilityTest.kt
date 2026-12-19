/*
 * SPDX-FileCopyrightText: 2025 Mneko contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.osfans.trime.mneko

import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe

class StabilityTest : BehaviorSpec({
    val cfg = TestFixtures.config()
    val text = "今天好累"
    val suffix = "喵 (－_－) zzZ"
    val enter = MnekoTrigger.ENTER
    val idle = MnekoTrigger.IDLE_FALLBACK

    Given("待执行任务的原文和焦点") {
        Then("C01 C11 清空、空白、读不到均不得用历史提交补写") {
            repeat(100) {
                for (value in listOf("", "   ", null)) {
                    val c = TestFixtures.committer(cfg)
                    val sink = FakeTextSink(value ?: text).apply { unreadable = value == null }
                    c.onTextCommitted(text)
                    c.confirm(idle, sink).applied shouldBe false
                    sink.writes shouldBe 0
                    sink.snapshot() shouldBe (value ?: text)
                }
            }
        }
        Then("C08 C18 同长度替换、光标移动、失焦均使原快照失效") {
            val original = EditorSnapshot(text.length, text, "")
            for (sink in listOf(FakeTextSink("明天起床"), FakeTextSink(text, 2), FakeTextSink(text + "甲", text.length))) {
                val c = TestFixtures.committer(cfg)
                c.onTextCommitted(text)
                c.confirm(idle, sink, original).applied shouldBe false
                c.confirm(enter, sink).applied shouldBe false
                sink.writes shouldBe 0
            }
            val c = TestFixtures.committer(cfg)
            c.onTextCommitted(text)
            val sink = FakeTextSink(text)
            c.confirm(MnekoTrigger.FINISH_INPUT, sink).applied shouldBe false
            sink.writes shouldBe 0
        }
        Then("C13 禁止场景在读取前拦截") {
            val contexts = listOf(
                TestFixtures.context(inputType = AndroidInputTypes.TYPE_CLASS_TEXT or AndroidInputTypes.TYPE_TEXT_VARIATION_PASSWORD),
                TestFixtures.context(inputType = AndroidInputTypes.TYPE_CLASS_TEXT or AndroidInputTypes.TYPE_TEXT_VARIATION_EMAIL_ADDRESS),
                TestFixtures.context(inputType = AndroidInputTypes.TYPE_CLASS_TEXT or AndroidInputTypes.TYPE_TEXT_VARIATION_URI),
                TestFixtures.context(inputType = AndroidInputTypes.TYPE_CLASS_NUMBER),
                TestFixtures.context(inputType = AndroidInputTypes.TYPE_CLASS_PHONE),
                TestFixtures.context(imeOptions = AndroidInputTypes.IME_ACTION_SEARCH),
                TestFixtures.context(asciiMode = true),
                TestFixtures.context(packageName = cfg.blockedPackages.first()),
            )
            for (context in contexts) {
                val sink = FakeTextSink(text)
                val c = TestFixtures.committer(cfg)
                c.onContextUpdated(context)
                c.onTextCommitted(text)
                c.confirm(enter, sink).applied shouldBe false
                sink.reads shouldBe 0
            }
        }
    }

    Given("写入位置与回滚") {
        Then("C02 C17 限长仅撤销新增片段，保留原文、句号和光标") {
            repeat(100) {
                val original = text.repeat(10) + "。"
                val sink = FakeTextSink(original).apply { maxTextLength = 43 }
                val c = TestFixtures.committer(cfg)
                c.onTextCommitted(original)
                c.setMoodOverride(original, com.osfans.trime.mneko.emotion.Mood.TIRED) shouldBe true
                c.confirm(enter, sink).applied shouldBe false
                sink.snapshot() shouldBe original
                sink.cursor shouldBe original.length
                sink.writes shouldBe 1
            }
        }
        Then("C17 未知限长仅写入三个字符，精确撤销后原句完整") {
            repeat(100) {
                val original = "$text。"
                val sink = FakeTextSink(original).apply { maxTextLength = original.length + 3 }
                val c = TestFixtures.committer(cfg)
                c.onTextCommitted(original)
                c.confirm(enter, sink).applied shouldBe false
                sink.snapshot() shouldBe original
                sink.cursor shouldBe original.length
                sink.writes shouldBe 1
                sink.deletes shouldBe 1
            }
        }
        Then("C03 忽略定位和删除，不得尝试写入") {
            repeat(100) {
                val sink = FakeTextSink("$text。").apply { ignoreMoves = true; ignoreDeletes = true }
                val c = TestFixtures.committer(cfg)
                c.onTextCommitted("$text。")
                c.confirm(enter, sink).applied shouldBe false
                sink.writes shouldBe 0
                sink.deletes shouldBe 0
                sink.snapshot() shouldBe "$text。"
            }
        }
        Then("C17 上限 43 且删除无效时，精确清除两个残留字符并恢复光标") {
            repeat(100) {
                val original = text.repeat(10) + "。"
                val sink = FakeTextSink(original).apply { ignoreDeletes = true; maxTextLength = 43 }
                val c = TestFixtures.committer(cfg)
                c.onTextCommitted(original)
                c.setMoodOverride(original, com.osfans.trime.mneko.emotion.Mood.TIRED) shouldBe true
                c.confirm(enter, sink).applied shouldBe false
                sink.snapshot() shouldBe original
                sink.cursor shouldBe 41
                sink.writes shouldBe 1
                sink.deletes shouldBe 1
                sink.rangeClears shouldBe 1
                c.suspended shouldBe false
            }
        }
        Then("C17 删除和区间替换均无效时停用当前会话，不重试、不删原标点") {
            val sink = FakeTextSink("$text。").apply {
                ignoreDeletes = true
                ignoreRangeClears = true
                maxTextLength = 7
            }
            val c = TestFixtures.committer(cfg)
            c.onTextCommitted("$text。")
            c.confirm(enter, sink).applied shouldBe false
            sink.snapshot() shouldBe (text + "喵 。")
            sink.rangeClears shouldBe 1
            c.suspended shouldBe true
            c.onTextCommitted(text)
            c.confirm(enter, sink).applied shouldBe false
            sink.writes shouldBe 1
            c.onEditorStarted()
            c.onContextUpdated(TestFixtures.context())
            c.onTextCommitted(text)
            c.confirm(idle, FakeTextSink(text)).applied shouldBe true
        }
    }

    Given("正常追加与撤销") {
        Then("停顿后补标点，只保留已有的一份后缀") {
            val c = TestFixtures.committer(cfg)
            val sink = FakeTextSink(text)
            c.onTextCommitted(text)
            c.confirm(idle, sink).applied shouldBe true
            val updated = FakeTextSink(sink.snapshot() + "。")
            c.onTextCommitted("。")
            c.confirm(enter, updated).applied shouldBe false
            updated.writes shouldBe 0
            updated.snapshot() shouldBe text + suffix + "。"
        }
        Then("C04 C05 C06 C09 C10 同一轮只写一次，撤销不补回，允许下一轮重发") {
            repeat(100) {
                for (mark in listOf("", "！！！")) {
                    val c = TestFixtures.committer(cfg)
                    repeat(2) {
                        val sink = FakeTextSink(text + mark)
                        c.onTextCommitted(text + mark)
                        c.confirm(if (it == 0) idle else enter, sink).applied shouldBe true
                        c.confirm(MnekoTrigger.KEYBOARD_HIDE, sink).applied shouldBe false
                        sink.snapshot() shouldBe text + suffix + mark
                        sink.cursor shouldBe sink.text.length
                        sink.deleteSurroundingText(suffix.length + mark.length)
                        c.confirm(enter, sink).applied shouldBe false
                        sink.snapshot() shouldBe text
                        sink.writes shouldBe 1
                    }
                }
            }
        }
    }
})
