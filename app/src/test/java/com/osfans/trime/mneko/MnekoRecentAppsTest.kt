/*
 * SPDX-FileCopyrightText: 2025 Mneko contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.osfans.trime.mneko

import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeSameInstanceAs

class MnekoRecentAppsTest :
    BehaviorSpec({
        Given("包名校验") {
            Then("常规包名通过") {
                MnekoRecentApps.isValidPackage("com.tencent.mm") shouldBe true
                MnekoRecentApps.isValidPackage("com.a1_2.b") shouldBe true
            }
            Then("空串、无点、中文与超长串被拒") {
                MnekoRecentApps.isValidPackage("") shouldBe false
                MnekoRecentApps.isValidPackage("android") shouldBe false
                MnekoRecentApps.isValidPackage("不是包名") shouldBe false
                MnekoRecentApps.isValidPackage("com." + "a".repeat(200)) shouldBe false
            }
        }

        Given("push 置顶与去重") {
            Then("新包名放到队首") {
                MnekoRecentApps.push(listOf("a.b"), "c.d") shouldContainExactly listOf("c.d", "a.b")
            }
            Then("已在队尾的包名提到队首") {
                MnekoRecentApps.push(listOf("a.b", "c.d"), "c.d") shouldContainExactly listOf("c.d", "a.b")
            }
            Then("队首相同时原样返回同一对象，调用方据此跳过写盘") {
                val existing = listOf("a.b", "c.d")
                MnekoRecentApps.push(existing, "a.b").shouldBeSameInstanceAs(existing)
            }
            Then("非法包名不进入历史") {
                val existing = listOf("a.b")
                MnekoRecentApps.push(existing, "android").shouldBeSameInstanceAs(existing)
            }
            Then("超过上限截断最旧的一条") {
                val existing = (1..3).map { "p$it.app" }
                val next = MnekoRecentApps.push(existing, "new.app", limit = 3)
                next shouldContainExactly listOf("new.app", "p1.app", "p2.app")
            }
        }

        Given("编解码") {
            Then("往返保持顺序") {
                val list = listOf("com.a.b", "com.c.d")
                MnekoRecentApps.decode(MnekoRecentApps.encode(list)) shouldContainExactly list
            }
            Then("空值与脏数据回退为空列表") {
                MnekoRecentApps.decode(null).shouldBeEmpty()
                MnekoRecentApps.decode("").shouldBeEmpty()
                MnekoRecentApps.decode("bad\ncom.a.b\nbad\ncom.a.b") shouldContainExactly listOf("com.a.b")
            }
        }
    })
