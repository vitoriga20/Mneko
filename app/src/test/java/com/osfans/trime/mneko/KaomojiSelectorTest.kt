/*
 * SPDX-FileCopyrightText: 2025 Mneko contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.osfans.trime.mneko

import com.osfans.trime.mneko.emotion.Mood
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe

class KaomojiSelectorTest :
    BehaviorSpec({
        val config = TestFixtures.config()
        val selector = KaomojiSelector(config.kaomoji)

        Given("确定性选取") {
            Then("同一句重复触发得到同一条") {
                val first = selector.select(Mood.TIRED, "今天好累")
                val second = selector.select(Mood.TIRED, "今天好累")
                first shouldBe second
                first shouldBe "(－_－) zzZ"
            }
            Then("索引符合 crc32 规则") {
                val variants = config.kaomoji.getValue("happy")
                val sentence = "真的好耶"
                val expected = variants[(Hashing.crc32(sentence) % variants.size).toInt()]
                selector.select(Mood.HAPPY, sentence) shouldBe expected
            }
        }

        Given("细类回退") {
            Then("细分类没有变体时回退到粗情绪") {
                val withoutLove = config.kaomoji + ("love" to emptyList())
                KaomojiSelector(withoutLove).select(Mood.LOVE, "喜欢你") shouldBe "(｡･ω･｡)"
            }
            Then("细分类有变体时优先使用细分类") {
                selector.select(Mood.SHY, "害羞") shouldBe "(〃▽〃)"
            }
        }

        Given("缺失条目") {
            Then("neutral 取手挑的中性精选") {
                val value = selector.select(Mood.NEUTRAL, "随便写点什么")
                (value in config.kaomoji.getValue("neutral")) shouldBe true
            }
            Then("neutral 精选为空时返回 null") {
                val noNeutral = config.kaomoji + ("neutral" to emptyList())
                KaomojiSelector(noNeutral).select(Mood.NEUTRAL, "随便写点什么").shouldBeNull()
            }
            Then("情绪无变体时返回 null 而不是抛异常") {
                val empty = config.kaomoji + ("happy" to emptyList())
                KaomojiSelector(empty).select(Mood.HAPPY, "真的好耶").shouldBeNull()
            }
        }
    })
