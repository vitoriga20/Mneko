/*
 * SPDX-FileCopyrightText: 2025 Mneko contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.osfans.trime.mneko.gate

import com.osfans.trime.mneko.AndroidInputTypes
import com.osfans.trime.mneko.SentenceTracker
import com.osfans.trime.mneko.TestFixtures
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe

class ContextGateTest :
    BehaviorSpec({
        val config = TestFixtures.config()
        val tracker =
            SentenceTracker(
                config.terminalChars,
                config.terminalMaxChars,
                config.maxScanChars,
                config.meowToken,
            )
        val gate = ContextGate.createDefault(tracker)

        fun reason(
            sentence: String,
            inputType: Int = AndroidInputTypes.TYPE_CLASS_TEXT,
            imeOptions: Int = 0,
            packageName: String = "com.example.chat",
            asciiMode: Boolean = false,
            cfg: com.osfans.trime.mneko.MnekoConfig = config,
        ): GateReason {
            val ctx =
                TestFixtures.context(
                    inputType = inputType,
                    imeOptions = imeOptions,
                    packageName = packageName,
                    asciiMode = asciiMode,
                )
            val result = gate.shouldApply(ctx, sentence, cfg)
            return result.reason
        }

        Given("硬 DENY") {
            Then("密码框") {
                reason("今天好累", AndroidInputTypes.TYPE_CLASS_TEXT or AndroidInputTypes.TYPE_TEXT_VARIATION_PASSWORD) shouldBe
                    GateReason.PASSWORD
            }
            Then("可见密码框") {
                reason(
                    "今天好累",
                    AndroidInputTypes.TYPE_CLASS_TEXT or AndroidInputTypes.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD,
                ) shouldBe GateReason.PASSWORD
            }
            Then("URI 框") {
                reason("今天好累", AndroidInputTypes.TYPE_CLASS_TEXT or AndroidInputTypes.TYPE_TEXT_VARIATION_URI) shouldBe
                    GateReason.URI
            }
            Then("邮箱框") {
                reason(
                    "今天好累",
                    AndroidInputTypes.TYPE_CLASS_TEXT or AndroidInputTypes.TYPE_TEXT_VARIATION_EMAIL_ADDRESS,
                ) shouldBe GateReason.EMAIL
            }
            Then("数字框") {
                reason("今天好累", AndroidInputTypes.TYPE_CLASS_NUMBER) shouldBe GateReason.NUMBER_ONLY
            }
            Then("电话框") {
                reason("今天好累", AndroidInputTypes.TYPE_CLASS_PHONE) shouldBe GateReason.PHONE
            }
            Then("代码类应用") {
                reason("今天好累", packageName = "com.termux") shouldBe GateReason.BLOCKED_PACKAGE
            }
            Then("ascii 直通态") {
                reason("今天好累", asciiMode = true) shouldBe GateReason.ASCII_MODE
            }
        }

        Given("软 DENY") {
            Then("搜索框默认禁用") {
                reason("今天好累", imeOptions = AndroidInputTypes.IME_ACTION_SEARCH) shouldBe GateReason.SEARCH
            }
            Then("配置允许搜索时放行") {
                val cfg = config.copy(allowInSearch = true)
                reason("今天好累", imeOptions = AndroidInputTypes.IME_ACTION_SEARCH, cfg = cfg) shouldBe
                    GateReason.ALLOWED
            }
            Then("单字不再拦截") {
                reason("好") shouldBe GateReason.ALLOWED
            }
            Then("两字放行") {
                reason("好了") shouldBe GateReason.ALLOWED
            }
            Then("超过 60 字") {
                reason("今天".repeat(31)) shouldBe GateReason.TOO_LONG
            }
            Then("已含喵") {
                reason("今天好累喵") shouldBe GateReason.ALREADY_MEOW
            }
            Then("命令前缀") {
                reason("/今天好累") shouldBe GateReason.COMMAND_MENTION
            }
            Then("提及语义") {
                reason("找@alice玩去") shouldBe GateReason.COMMAND_MENTION
            }
        }

        Given("语言判定") {
            Then("英文句汉字不足") {
                reason("hello world") shouldBe GateReason.TOO_FEW_CJK
            }
            Then("符号句汉字不足") {
                reason("...") shouldBe GateReason.TOO_FEW_CJK
            }
            Then("纯数字") {
                reason("1+1=2") shouldBe GateReason.TOO_FEW_CJK
            }
            Then("汉字占比不足") {
                reason("今天天气 hello hello hello hello") shouldBe GateReason.LOW_CJK_RATIO
            }
            Then("正常中文句放行") {
                reason("今天的会议真的好长") shouldBe GateReason.ALLOWED
            }
        }
    })
