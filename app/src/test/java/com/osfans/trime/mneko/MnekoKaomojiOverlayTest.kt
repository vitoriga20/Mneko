/*
 * SPDX-FileCopyrightText: 2025 Mneko contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.osfans.trime.mneko

import com.osfans.trime.mneko.emotion.Mood
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe

class MnekoKaomojiOverlayTest :
    BehaviorSpec({
        val limits = KaomojiEditLimits(maxPerMood = 2, maxTotal = 3, maxHidden = 2)

        Given("添加自定义颜文字") {
            Then("合法条目进入对应情绪层") {
                val outcome = MnekoKaomojiOverlay.EMPTY.add(Mood.LOVE, " (づ￣ ³￣)づ ", limits)
                outcome.isSuccess shouldBe true
                outcome.overlay.mineOf(Mood.LOVE) shouldContainExactly listOf("(づ￣ ³￣)づ")
            }
            Then("空字符串被拒绝") {
                MnekoKaomojiOverlay.EMPTY.add(Mood.HAPPY, "   ", limits).error shouldBe KaomojiEditError.BLANK
            }
            Then("超过 16 码点被拒绝") {
                val tooLong = "(" + "a".repeat(KaomojiRules.MAX_CODE_POINTS) + ")"
                MnekoKaomojiOverlay.EMPTY.add(Mood.HAPPY, tooLong, limits).error shouldBe KaomojiEditError.TOO_LONG
            }
            Then("含 Emoji 被拒绝") {
                MnekoKaomojiOverlay.EMPTY.add(Mood.HAPPY, "(^_^)😀", limits).error shouldBe KaomojiEditError.EMOJI
            }
            Then("重复条目被拒绝") {
                val once = MnekoKaomojiOverlay.EMPTY.add(Mood.HAPPY, "(^_^)", limits).overlay
                once.add(Mood.HAPPY, "(^_^)", limits).error shouldBe KaomojiEditError.DUPLICATE
            }
            Then("单类超过上限被拒绝") {
                val full = MnekoKaomojiOverlay(mine = mapOf("happy" to listOf("(1)", "(2)")))
                full.add(Mood.HAPPY, "(3)", limits).error shouldBe KaomojiEditError.LIMIT
            }
            Then("总量超过上限被拒绝") {
                val full =
                    MnekoKaomojiOverlay(
                        mine = mapOf("happy" to listOf("(1)", "(2)"), "sad" to listOf("(3)")),
                    )
                full.add(Mood.CUTE, "(4)", limits).error shouldBe KaomojiEditError.LIMIT
            }
            Then("添加被禁用的条目等于恢复使用") {
                val hidden = MnekoKaomojiOverlay(hidden = setOf("(^_^)"))
                val outcome = hidden.add(Mood.HAPPY, "(^_^)", limits)
                outcome.isSuccess shouldBe true
                outcome.overlay.isHidden("(^_^)") shouldBe false
                outcome.overlay.mineOf(Mood.HAPPY) shouldContainExactly listOf("(^_^)")
            }
        }

        Given("删除自定义颜文字") {
            Then("删除后该情绪没有条目时键被移除") {
                val overlay = MnekoKaomojiOverlay(mine = mapOf("happy" to listOf("(1)")))
                overlay.remove(Mood.HAPPY, "(1)").mine.isEmpty() shouldBe true
            }
            Then("删除不存在的条目不改变对象") {
                val overlay = MnekoKaomojiOverlay(mine = mapOf("happy" to listOf("(1)")))
                overlay.remove(Mood.HAPPY, "(2)") shouldBe overlay
            }
        }

        Given("禁用内置条目") {
            Then("隐藏后可恢复") {
                val hidden = MnekoKaomojiOverlay.EMPTY.hide("(^_^)", limits).overlay
                hidden.isHidden("(^_^)") shouldBe true
                hidden.unhide("(^_^)").isHidden("(^_^)") shouldBe false
            }
            Then("超过禁用上限被拒绝") {
                val full = MnekoKaomojiOverlay(hidden = setOf("(1)", "(2)"))
                full.hide("(3)", limits).error shouldBe KaomojiEditError.LIMIT
            }
        }

        Given("清空") {
            val overlay =
                MnekoKaomojiOverlay(
                    mine = mapOf("happy" to listOf("(1)")),
                    hidden = setOf("(2)"),
                )
            Then("清空自定义不影响禁用清单") {
                overlay.clearMine().mine.isEmpty() shouldBe true
                overlay.clearMine().hidden shouldBe setOf("(2)")
            }
            Then("清空禁用不影响自定义") {
                overlay.clearHidden().hidden.isEmpty() shouldBe true
                overlay.clearHidden().mineOf(Mood.HAPPY) shouldContainExactly listOf("(1)")
            }
        }

        Given("持久化编解码") {
            val overlay =
                MnekoKaomojiOverlay(
                    mine = mapOf("happy" to listOf("(1)"), "love" to listOf("(2)")),
                    hidden = setOf("(3)"),
                )
            Then("往返后内容不变") {
                MnekoKaomojiCodec.decode(MnekoKaomojiCodec.encode(overlay)) shouldBe overlay
            }
            Then("空值与坏数据回退空覆盖") {
                MnekoKaomojiCodec.decode(null) shouldBe MnekoKaomojiOverlay.EMPTY
                MnekoKaomojiCodec.decode("{not json") shouldBe MnekoKaomojiOverlay.EMPTY
            }
        }
    })
