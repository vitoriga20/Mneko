/*
 * SPDX-FileCopyrightText: 2025 Mneko contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.osfans.trime.mneko

import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe

class InputSessionTest : BehaviorSpec({
    Given("发送快照和语音结果只能属于当前输入轮次") {
        Then("标点后继续打字会替换旧任务，组字或切框后取消") {
            val session = InputSession()
            val first = session.armForSend(EditorSnapshot(2, "好。", ""))
            first.trigger shouldBe MnekoTrigger.ENTER
            val next = session.armForSend(EditorSnapshot(3, "好。好", ""))
            next.trigger shouldBe MnekoTrigger.ENTER
            (session.pending === first) shouldBe false
            session.cancel()
            session.pending shouldBe null
        }
        Then("同文新输入不可被旧事件或重复发送抢走") {
            val session = InputSession()
            val snapshot = EditorSnapshot(1, "好", "")
            val old = session.armForSend(snapshot)
            val newer = session.armForSend(snapshot)
            session.take(old) shouldBe null
            session.take() shouldBe newer
            session.take(newer) shouldBe null
            session.take() shouldBe null
        }
        Then("改字作废原快照，只能消费最后一次输入") {
            val session = InputSession()
            val stale = session.armForSend(EditorSnapshot(2, "也会", ""))
            session.cancel()
            session.take() shouldBe null
            val corrected = EditorSnapshot(2, "也好", "")
            session.armForSend(corrected)
            session.take(stale) shouldBe null
            session.take()?.snapshot shouldBe corrected
            session.take() shouldBe null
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
