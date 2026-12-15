/*
 * SPDX-FileCopyrightText: 2025 Mneko contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.osfans.trime.mneko

import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe

class MnekoOverridesTest :
    BehaviorSpec({
        val config = TestFixtures.config()

        Given("空覆盖") {
            Then("配置原样返回") {
                MnekoOverrides.EMPTY.applyTo(config) shouldBe config
            }
        }

        Given("范围收敛") {
            Then("curated_weight 超出 0..1 时被夹住") {
                MnekoOverrides(curatedWeight = 1.5).applyTo(config).kaomojiSelection.curatedWeight shouldBe 1.0
                MnekoOverrides(curatedWeight = -1.0).applyTo(config).kaomojiSelection.curatedWeight shouldBe 0.0
            }
            Then("avoid_recent 为负时归零") {
                MnekoOverrides(avoidRecent = -5).applyTo(config).kaomojiSelection.avoidRecent shouldBe 0
            }
            Then("中性阈值不得高于颜文字阈值") {
                val applied = MnekoOverrides(kaomojiMinConfidence = 0.2, neutralMaxConfidence = 0.9).applyTo(config)
                applied.emotion.kaomojiMinConfidence shouldBe 0.2
                applied.emotion.neutralMaxConfidence shouldBe 0.2
            }
        }

        Given("开关") {
            Then("可以关闭材料库与总开关") {
                val applied = MnekoOverrides(enabled = false, libraryEnabled = false).applyTo(config)
                applied.enabled shouldBe false
                applied.kaomojiLibrary.enabled shouldBe false
            }
        }

        Given("闸门覆盖") {
            Then("搜索框开关可以单独打开") {
                MnekoOverrides(allowInSearch = true).applyTo(config).allowInSearch shouldBe true
            }
            Then("黑名单按完整列表替换，空列表表示不屏蔽任何应用") {
                MnekoOverrides(blockedPackages = listOf("com.example.chat"))
                    .applyTo(config)
                    .blockedPackages shouldBe listOf("com.example.chat")
                MnekoOverrides(blockedPackages = emptyList()).applyTo(config).blockedPackages.shouldBeEmpty()
            }
            Then("非法包名与重复项被丢弃") {
                val applied =
                    MnekoOverrides(
                        blockedPackages = listOf("com.example.chat", "com.example.chat", "不是包名", ""),
                    ).applyTo(config)
                applied.blockedPackages shouldBe listOf("com.example.chat")
            }
            Then("整份覆盖都写坏时回落到出厂黑名单") {
                MnekoOverrides(blockedPackages = listOf("不是包名", ""))
                    .applyTo(config)
                    .blockedPackages shouldBe config.blockedPackages
            }
            Then("未覆盖时沿用出厂黑名单") {
                MnekoOverrides.EMPTY.applyTo(config).blockedPackages shouldBe config.blockedPackages
            }
        }

        Given("合并结果") {
            Then("极端覆盖值也能通过配置校验") {
                val applied =
                    MnekoOverrides(
                        enabled = true,
                        libraryEnabled = false,
                        avoidRecent = -1,
                        curatedWeight = 3.0,
                        kaomojiMinConfidence = -0.5,
                        neutralMaxConfidence = 2.0,
                    ).applyTo(config)
                MnekoConfigLoader.validate(applied).shouldBeEmpty()
            }
        }
    })
