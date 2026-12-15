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
            mine: Map<String, List<String>> = emptyMap(),
            hidden: Set<String> = emptySet(),
        ): Map<String, KaomojiPool> = KaomojiLibrary.load(
            readAsset = { path -> assets[path]?.toByteArray() },
            indexAsset = indexAsset,
            curated = curated,
            mine = mine,
            hidden = hidden,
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
                merged.getValue("neutral").all.shouldBeEmpty()
            }
            Then("材料库按细分类归并，不再折叠到粗情绪") {
                merged.getValue("happy").all shouldContainExactly listOf("(CURATED)", "(^_^)")
                merged.getValue("cute").all.shouldBeEmpty()
                merged.getValue("love").all shouldContainExactly listOf("(3_3)")
                merged.getValue("shy").all shouldContainExactly listOf("(//_//)")
                merged.getValue("sad").all.shouldBeEmpty()
                merged.getValue("fear").all shouldContainExactly listOf("(O_O)")
            }
            Then("精选与材料库分层保留，供选择器按权重抽取") {
                merged.getValue("happy").curated shouldContainExactly listOf("(CURATED)")
                merged.getValue("happy").library shouldContainExactly listOf("(^_^)")
                merged.getValue("love").curated.shouldBeEmpty()
                merged.getValue("love").library shouldContainExactly listOf("(3_3)")
            }
            Then("超长、Emoji、重复与缺失文件均被过滤") {
                merged.getValue("happy").size shouldBe 2
                merged.values.sumOf { it.size } shouldBe 5
            }
        }

        Given("自定义与禁用") {
            val assets =
                mapOf(
                    "lib/index.json" to
                        """
                        {"schema":1,"taxonomy":[
                          {"id":"happy","app_emotion":"happy","file":"categories/happy.json"}
                        ]}
                        """.trimIndent(),
                    "lib/categories/happy.json" to """["(^_^)","(HIDDEN)"]""",
                )
            val merged =
                load(
                    assets,
                    curated = mapOf("happy" to listOf("(CURATED)")),
                    mine = mapOf("happy" to listOf("(MINE)", "(CURATED)")),
                    hidden = setOf("(HIDDEN)", "(CURATED)"),
                )

            Then("自定义条目独立成层并去重") {
                merged.getValue("happy").mine shouldContainExactly listOf("(MINE)")
            }
            Then("禁用同时作用于精选与材料库") {
                merged.getValue("happy").curated.shouldBeEmpty()
                merged.getValue("happy").library shouldContainExactly listOf("(^_^)")
            }
            Then("三层合并不重复") {
                merged.getValue("happy").all shouldContainExactly listOf("(MINE)", "(^_^)")
            }
        }

        Given("材料库关闭") {
            Then("自定义条目仍然保留") {
                val pools =
                    KaomojiLibrary.curatedOnly(
                        curated = mapOf("happy" to listOf("(CURATED)")),
                        mine = mapOf("happy" to listOf("(MINE)")),
                        hidden = setOf("(CURATED)"),
                    )
                pools.getValue("happy").curated.shouldBeEmpty()
                pools.getValue("happy").mine shouldContainExactly listOf("(MINE)")
            }
        }

        Given("分类清单缺失") {
            Then("只保留配置精选，不抛异常") {
                val merged =
                    KaomojiLibrary.load(
                        readAsset = { null },
                        indexAsset = "index.json",
                        curated = mapOf("happy" to listOf("(＾▽＾)")),
                    )
                merged.getValue("happy").all shouldContainExactly listOf("(＾▽＾)")
                merged.getValue("cute").all.shouldBeEmpty()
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
                // 清洗后只保留热门站与老牌词库里的干净条目（原两万条里大半是模板变体）
                (total > 1_000) shouldBe true
                // neutral 只保留手挑精选，材料库对应分类（含大量抓取噪声）不得注入
                merged.getValue("neutral").all shouldContainExactly
                    TestFixtures.config().kaomoji.getValue("neutral")
                for (pool in merged.values) {
                    val variants = pool.all
                    variants.distinct().size shouldBe variants.size
                    for (variant in variants) {
                        (variant.codePointCount(0, variant.length) <= KaomojiRules.MAX_CODE_POINTS) shouldBe true
                        (KaomojiRules.containsEmoji(variant)) shouldBe false
                    }
                }
            }
        }
    })
