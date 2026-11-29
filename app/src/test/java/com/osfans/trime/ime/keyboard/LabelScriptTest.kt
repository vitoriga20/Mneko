/*
 * SPDX-FileCopyrightText: 2025 Mneko contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.osfans.trime.ime.keyboard

import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe

class LabelScriptTest :
    BehaviorSpec({
        beforeEach {
            LabelScript.reset()
        }

        afterSpec {
            LabelScript.reset()
        }

        Given("简体方案") {
            When("请求显示中文文案") {
                Then("原样返回且不调用转换器") {
                    var calls = 0
                    LabelScript.converter = {
                        calls++
                        "轉換結果"
                    }
                    LabelScript.display("隐藏", simplified = true) shouldBe "隐藏"
                    calls shouldBe 0
                }
            }
        }

        Given("繁体方案") {
            When("请求显示中文文案") {
                Then("交给转换器转成繁体") {
                    LabelScript.converter = { input -> if (input == "隐藏") "隱藏" else input }
                    LabelScript.display("隐藏", simplified = false) shouldBe "隱藏"
                }
            }

            When("文案不含汉字") {
                Then("英文、数字、符号与空串都原样返回") {
                    var calls = 0
                    LabelScript.converter = {
                        calls++
                        it
                    }
                    LabelScript.display("Shift", simplified = false) shouldBe "Shift"
                    LabelScript.display("123", simplified = false) shouldBe "123"
                    LabelScript.display("←", simplified = false) shouldBe "←"
                    LabelScript.display("", simplified = false) shouldBe ""
                    calls shouldBe 0
                }
            }

            When("重复请求同一文案") {
                Then("命中缓存，只转换一次") {
                    var calls = 0
                    LabelScript.converter = {
                        calls++
                        "隱藏"
                    }
                    LabelScript.display("隐藏", simplified = false) shouldBe "隱藏"
                    LabelScript.display("隐藏", simplified = false) shouldBe "隱藏"
                    calls shouldBe 1
                }
            }

            When("转换器抛异常") {
                Then("降级为原文且不再重试") {
                    var calls = 0
                    LabelScript.converter = {
                        calls++
                        error("native lib missing")
                    }
                    LabelScript.display("隐藏", simplified = false) shouldBe "隐藏"
                    LabelScript.display("全选", simplified = false) shouldBe "全选"
                    calls shouldBe 1
                }
            }
        }
    })
