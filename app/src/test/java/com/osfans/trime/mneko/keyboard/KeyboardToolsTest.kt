// SPDX-License-Identifier: GPL-3.0-or-later
package com.osfans.trime.mneko.keyboard

import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe
import java.io.File
import kotlin.math.hypot

class KeyboardToolsTest : BehaviorSpec({
    Given("工具栏排序和容量") {
        Then("工具箱可以拖动，不可移除，满六个时拒绝添加") {
            val order = ToolOrder(null)
            order.move("tools", 5)
            order.items.last() shouldBe "tools"
            order.remove("tools") shouldBe false
            order.add("emoji") shouldBe false
            order.remove("voice") shouldBe true
            order.add("emoji") shouldBe true
            order.add("emoji") shouldBe false
            ToolOrder(order.items.joinToString(",")).items shouldBe order.items
            order.reset()
            order.items shouldBe ToolOrder.default
        }
        Then("旧版配置始终能找回工具箱") {
            val order = ToolOrder("ime,ime,cat,clip,hide,voice,emoji,unknown")
            order.items.first() shouldBe "tools"
            order.items.size shouldBe 6
            order.items.forEach { order.remove(it) }
            order.items shouldBe listOf("tools")
        }
    }
    Given("离线手写数据") {
        Then("字形网络和拼音表可用") {
            val assets = File("src/main/assets/mneko/keyboard")
            val net = File(assets, "shapes.bin").inputStream().use { ShapeNetwork(it) }
            val readings = File(assets, "readings.tsv").readLines().toSet()
            val examples = mapOf(
                '十' to listOf(listOf(3, 13, 29, 13), listOf(16, 2, 16, 29)),
                '人' to listOf(listOf(16, 3, 14, 14, 10, 22, 4, 28), listOf(15, 12, 20, 22, 28, 28)),
                '中' to listOf(listOf(5, 8, 5, 22), listOf(5, 8, 27, 8, 27, 22), listOf(5, 21, 27, 21), listOf(16, 2, 16, 30)),
            )
            for ((expected, paths) in examples) {
                val image = FloatArray(32 * 32)
                for (i in image.indices) for (line in paths) for (j in 2 until line.size step 2) {
                    val x = i % 32 - line[j - 2]
                    val y = i / 32 - line[j - 1]
                    val dx = line[j] - line[j - 2]
                    val dy = line[j + 1] - line[j - 1]
                    val t = ((x * dx + y * dy).toFloat() / (dx * dx + dy * dy)).coerceIn(0f, 1f)
                    val coverage = 1.575f - hypot(x - t * dx, y - t * dy)
                    image[i] = maxOf(image[i], coverage.coerceAtMost(1f))
                }
                val scores = net.predict(image)
                net.alphabet[scores.indices.maxBy { scores[it] }] shouldBe expected
            }
            readings.containsAll(listOf("陈\tchén", "千\tqiān", "语\tyǔ")) shouldBe true
        }
    }
})
