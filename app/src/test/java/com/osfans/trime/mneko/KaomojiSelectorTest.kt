/*
 * SPDX-FileCopyrightText: 2025 Mneko contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.osfans.trime.mneko

import com.osfans.trime.mneko.emotion.Mood
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import kotlin.random.Random

class KaomojiSelectorTest :
    BehaviorSpec({
        val config = TestFixtures.config()

        fun selector(
            pools: Map<String, KaomojiPool>,
            avoidRecent: Int = 0,
            curatedWeight: Double = 0.5,
            mineWeight: Double = 0.0,
            seed: Int = 7,
        ) = KaomojiSelector(
            pools = pools,
            selection = KaomojiSelectionConfig(
                avoidRecent = avoidRecent,
                curatedWeight = curatedWeight,
                mineWeight = mineWeight,
            ),
            random = Random(seed),
        )

        Given("细类回退") {
            Then("细分类池为空时回退到粗情绪") {
                val pools = KaomojiLibrary.curatedOnly(config.kaomoji) + ("love" to KaomojiPool())
                selector(pools).select(Mood.LOVE) shouldBe "(｡･ω･｡)"
            }
            Then("细分类有变体时优先使用细分类") {
                selector(KaomojiLibrary.curatedOnly(config.kaomoji)).select(Mood.SHY) shouldBe "(〃▽〃)"
            }
        }

        Given("缺失条目") {
            Then("neutral 取手挑的中性精选") {
                val value = selector(KaomojiLibrary.curatedOnly(config.kaomoji)).select(Mood.NEUTRAL)
                (value in config.kaomoji.getValue("neutral")) shouldBe true
            }
            Then("neutral 精选为空时返回 null") {
                val pools = KaomojiLibrary.curatedOnly(config.kaomoji) + ("neutral" to KaomojiPool())
                selector(pools).select(Mood.NEUTRAL).shouldBeNull()
            }
            Then("情绪池为空时返回 null 而不是抛异常") {
                val pools = KaomojiLibrary.curatedOnly(config.kaomoji) + ("happy" to KaomojiPool())
                selector(pools).select(Mood.HAPPY).shouldBeNull()
            }
        }

        Given("层内随机") {
            val pool =
                KaomojiPool(
                    curated = listOf("(c1)", "(c2)"),
                    library = listOf("(l1)", "(l2)", "(l3)"),
                )
            Then("同一情绪多次抽取都落在池内且有变化") {
                val subject = selector(mapOf("happy" to pool))
                val hits = List(30) { subject.select(Mood.HAPPY) }
                (hits.all { it in pool.all }) shouldBe true
                (hits.toSet().size > 1) shouldBe true
            }
            Then("相同种子得到相同序列") {
                val first = selector(mapOf("happy" to pool)).let { s -> List(10) { s.select(Mood.HAPPY) } }
                val second = selector(mapOf("happy" to pool)).let { s -> List(10) { s.select(Mood.HAPPY) } }
                first shouldBe second
            }
        }

        Given("精选加权") {
            val pool =
                KaomojiPool(
                    curated = listOf("(c1)", "(c2)"),
                    library = listOf("(l1)", "(l2)", "(l3)", "(l4)"),
                )
            Then("权重为 1 时只抽精选") {
                val subject = selector(mapOf("happy" to pool), curatedWeight = 1.0)
                (List(20) { subject.select(Mood.HAPPY) }.all { it in pool.curated }) shouldBe true
            }
            Then("权重为 0 时只抽材料库") {
                val subject = selector(mapOf("happy" to pool), curatedWeight = 0.0)
                (List(20) { subject.select(Mood.HAPPY) }.all { it in pool.library }) shouldBe true
            }
            Then("精选层为空时自动落到材料库") {
                val subject = selector(mapOf("happy" to KaomojiPool(library = pool.library)), curatedWeight = 1.0)
                (List(10) { subject.select(Mood.HAPPY) }.all { it in pool.library }) shouldBe true
            }
            Then("材料库为空时只用精选") {
                val subject = selector(mapOf("happy" to KaomojiPool(curated = pool.curated)), curatedWeight = 0.0)
                (List(10) { subject.select(Mood.HAPPY) }.all { it in pool.curated }) shouldBe true
            }
        }

        Given("我的层") {
            val pool =
                KaomojiPool(
                    curated = listOf("(c1)"),
                    mine = listOf("(m1)", "(m2)"),
                    library = listOf("(l1)", "(l2)"),
                )
            Then("我的占比为 1 时只抽自己添加的") {
                val subject = selector(mapOf("happy" to pool), curatedWeight = 0.0, mineWeight = 1.0)
                (List(20) { subject.select(Mood.HAPPY) }.all { it in pool.mine }) shouldBe true
            }
            Then("我的层为空时回落到精选") {
                val subject =
                    selector(
                        mapOf("happy" to KaomojiPool(curated = pool.curated, library = pool.library)),
                        curatedWeight = 1.0,
                        mineWeight = 1.0,
                    )
                (List(10) { subject.select(Mood.HAPPY) }.all { it in pool.curated }) shouldBe true
            }
            Then("我的层不为空时按权重参与抽取") {
                val subject = selector(mapOf("happy" to pool), curatedWeight = 0.4, mineWeight = 0.4)
                val hits = List(200) { subject.select(Mood.HAPPY) }
                (hits.any { it in pool.mine }) shouldBe true
                (hits.any { it in pool.library }) shouldBe true
            }
            Then("三层都为空时返回 null") {
                selector(mapOf("happy" to KaomojiPool())).select(Mood.HAPPY).shouldBeNull()
            }
        }

        Given("避免最近重复") {
            val pool = KaomojiPool(library = listOf("(1)", "(2)", "(3)", "(4)", "(5)"))
            Then("连续抽取不会命中最近两条") {
                val subject = selector(mapOf("sad" to pool), avoidRecent = 2, curatedWeight = 0.0)
                val sequence = List(20) { subject.select(Mood.SAD) }
                for (i in 2 until sequence.size) {
                    (sequence[i] != sequence[i - 1]) shouldBe true
                    (sequence[i] != sequence[i - 2]) shouldBe true
                }
            }
            Then("去重窗口大于层内条目数时允许整层重抽") {
                val subject =
                    selector(
                        mapOf("happy" to KaomojiPool(curated = listOf("(x)"))),
                        avoidRecent = 5,
                        curatedWeight = 1.0,
                    )
                subject.select(Mood.HAPPY) shouldBe "(x)"
                subject.select(Mood.HAPPY) shouldBe "(x)"
            }
            Then("去重窗口为 0 时不去重") {
                val subject =
                    selector(
                        mapOf("happy" to KaomojiPool(curated = listOf("(x)"))),
                        avoidRecent = 0,
                        curatedWeight = 1.0,
                    )
                List(5) { subject.select(Mood.HAPPY) } shouldBe List(5) { "(x)" }
            }
        }
    })
