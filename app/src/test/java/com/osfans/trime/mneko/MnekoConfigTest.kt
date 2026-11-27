/*
 * SPDX-FileCopyrightText: 2025 Mneko contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.osfans.trime.mneko

import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import java.io.File

class MnekoConfigTest :
    BehaviorSpec({
        Given("测试夹具配置") {
            Then("可以解析且校验通过") {
                val config = TestFixtures.config()
                MnekoConfigLoader.validate(config).shouldBeEmpty()
            }
        }

        Given("生产配置") {
            val file = File("src/main/assets/mneko/mneko_config.json")
            Then("存在且不超过 64KB") {
                file.exists() shouldBe true
                (file.length() <= MnekoConfigLoader.MAX_CONFIG_BYTES) shouldBe true
            }
            Then("可解析、校验通过、每个细分类至少两个变体") {
                val config = file.inputStream().use { MnekoConfigLoader.load(it) }
                config shouldNotBe null
                val loaded = config!!
                MnekoConfigLoader.validate(loaded).shouldBeEmpty()
                for (mood in com.osfans.trime.mneko.emotion.Mood.entries) {
                    (loaded.kaomoji.getValue(mood.configName).size >= 2) shouldBe true
                }
            }
            Then("内置情绪模型资产存在且 sha256 与配置一致") {
                val loaded = file.inputStream().use { MnekoConfigLoader.load(it) }!!
                val modelConfig = loaded.emotion.model
                modelConfig shouldNotBe null
                (modelConfig!!.enabled) shouldBe true
                val asset = File("src/main/assets/${modelConfig.asset}")
                asset.exists() shouldBe true
                val bytes = asset.readBytes()
                com.osfans.trime.mneko.emotion.EmotionModel.sha256(bytes) shouldBe modelConfig.sha256
                com.osfans.trime.mneko.emotion.EmotionModel.load(bytes) shouldNotBe null
            }
        }
    })
