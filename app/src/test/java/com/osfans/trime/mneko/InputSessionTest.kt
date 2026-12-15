/*
 * SPDX-FileCopyrightText: 2025 Mneko contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.osfans.trime.mneko

import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe

class InputSessionTest : BehaviorSpec({
    Given("定时任务与语音结果只能属于当前输入轮次") {
        Then("标点后继续打字会替换旧任务，组字或切框后取消") {
            val session = InputSession()
            val cfg = TestFixtures.config()
            val first = session.schedule(EditorSnapshot(2, "好。", ""), cfg)
            first.delayMs shouldBe cfg.terminalFallbackMs
            val next = session.schedule(EditorSnapshot(3, "好。好", ""), cfg)
            next.delayMs shouldBe cfg.idleFallbackMs
            (session.pending === first) shouldBe false
            session.cancel()
            session.pending shouldBe null
        }
        Then("同文新输入不可被旧计时器或重复收起抢走") {
            val session = InputSession()
            val snapshot = EditorSnapshot(1, "好", "")
            val cfg = TestFixtures.config()
            val old = session.schedule(snapshot, cfg)
            val newer = session.schedule(snapshot, cfg)
            session.take(old) shouldBe null
            session.take() shouldBe newer
            session.take(newer) shouldBe null
            session.take() shouldBe null
        }
        Then("虚拟时钟覆盖两组延迟边界、回车和收键盘竞争") {
            val cfg = TestFixtures.config()
            for ((text, due) in listOf("好。" to 250L, "好" to 300L)) {
                for (at in listOf(due - 1, due, due + 1)) {
                    val session = InputSession()
                    val task = session.schedule(EditorSnapshot(text.length, text, ""), cfg)
                    val events = listOf(
                        task.delayMs to task.trigger,
                        at to MnekoTrigger.ENTER,
                        at to MnekoTrigger.KEYBOARD_HIDE,
                    )
                    for (timeline in listOf(events, events.reversed())) {
                        val current = session.schedule(task.snapshot, cfg)
                        val winners = timeline.sortedBy { it.first }.filter { (_, trigger) ->
                            if (trigger == task.trigger) session.take(current) != null else session.take() != null
                        }
                        winners.size shouldBe 1
                        winners.single().first shouldBe minOf(at, due)
                        if (at > due) winners.single().second shouldBe task.trigger
                    }
                }
            }
        }
        Then("旧语音结果既不跨框写入也不取消新结果") {
            val session = InputSession()
            val old = session.beginVoice()
            session.cancel()
            val fresh = session.beginVoice()
            session.acceptVoice(old) shouldBe false
            session.acceptVoice(fresh) shouldBe true
            session.acceptVoice(fresh) shouldBe false
        }
        Then("外部新增的整句和剪贴板来源均不触发") {
            InputSource.EXTERNAL.eligible shouldBe false
            InputSource.PASTE.eligible shouldBe false
        }
    }
})
