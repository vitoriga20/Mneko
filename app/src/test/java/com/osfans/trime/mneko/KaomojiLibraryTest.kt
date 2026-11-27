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
import java.io.File

class KaomojiLibraryTest :
    BehaviorSpec({
        fun load(
            assets: Map<String, String>,
            indexAsset: String = "lib/index.json",
            curated: Map<String, List<String>> = emptyMap(),
        ): Map<String, List<String>> =
            KaomojiLibrary.load(
                readAsset = { path -> assets[path]?.toByteArray() },
                indexAsset = indexAsset,
                curated = curated,
            )

        Given("材料库合并") {
            val assets =
                mapOf(
                    "lib/index.json" to
                        """
                        {"schema":1,"taxonomy":[
                          {"id":"happy","app_emotion":"happy","file":"categories/happy.json"},
                          {"id":"love","app_emotion":"cute","file":"categories/love.json"},
                          {"id":"shy","app_emotion":"cute","file":"categories/shy.json"},
                          {"id":"fear","app_emotion":"sad","file":"categories/fear.json"},
                          {"id":"neutral","app_emotion":"neutral","file":"categories/neutral.json"},
                          {"id":"broken","app_emotion":"happy","file":"categories/missing.json"}
                        ]}
                        """.trimIndent(),
                    "lib/categories/happy.json" to """["(^_^)","(CURATED)","(☺)","(12345678901234567)"]""",
                    "lib/categories/love.json" to """["(3_3)","(^_^)"]""",
                    "lib/categories/shy.json" to """["(//_//)"]""",
                    "lib/categories/fear.json" to """["(O_O)"]""",
                    "lib/categories/neutral.json" to """["(=_=)"]""",
                )
            val merged = load(assets, curated = mapOf("happy" to listOf("(CURATED)")))

            Then("12 类细情绪键齐全，neutral 恒为空") {
                merged.keys shouldBe Mood.kaomojiOrder.map { it.configName }.toSet()
                merged.getValue("neutral").shouldBeEmpty()
            }
            Then("材料库按细分类归并，不再折叠到粗情绪") {
                merged.getValue("happy").shouldContainExactly(listOf("(CURATED)", "(^_^)"))
                merged.getValue("cute").shouldBeEmpty()
                merged.getValue("love").shouldContainExactly(listOf("(3_3)"))
                merged.getValue("shy").shouldContainExactly(listOf("(//_//)"))
                merged.getValue("sad").shouldBeEmpty()
                merged.getValue("fear").shouldContainExactly(listOf("(O_O)"))
            }
            Then("超长、Emoji、重复与缺失文件均被过滤") {
                merged.getValue("happy").size shouldBe 2
                merged.values.flatten().size shouldBe 5
            }
        }

        Given("清单缺失") {
            Then("只保留配置精选，不抛异常") {
                val merged =
                    KaomojiLibrary.load(
                        readAsset = { null },
                        indexAsset = "index.json",
                        curated = mapOf("happy" to listOf("(＾▽＾)")),
                    )
                merged.getValue("happy") shouldContainExactly listOf("(＾▽＾)")
                merged.getValue("cute").shouldBeEmpty()
            }
        }

        Given("生产 assets 中的材料库") {
            Then("可加载、全部满足 App 规格") {
                val merged =
                    KaomojiLibrary.load(
                        readAsset = { path ->
                            File("src/main/assets", path).takeIf { it.isFile }?.readBytes()
                        },
                        indexAsset = "mneko/kaomoji/index.json",
                        curated = TestFixtures.config().kaomoji,
                    )
                val total = merged.values.sumOf { it.size }
                (total > 10_000) shouldBe true
                // neutral 只保留手挑精选，材料库对应分类（含大量抓取噪声）不得注入
                merged.getValue("neutral") shouldContainExactly
                    TestFixtures.config().kaomoji.getValue("neutral")
                for (variants in merged.values) {
                    variants.distinct().size shouldBe variants.size
                    for (variant in variants) {
                        (variant.codePointCount(0, variant.length) <= KaomojiRules.MAX_CODE_POINTS) shouldBe true
                        (KaomojiRules.containsEmoji(variant)) shouldBe false
                    }
                }
            }
        }
    })
