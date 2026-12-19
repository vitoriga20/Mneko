/*
 * SPDX-FileCopyrightText: 2025 Mneko contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.osfans.trime.mneko

import com.osfans.trime.mneko.emotion.EmotionModel
import com.osfans.trime.mneko.emotion.TinyEmotionModel
import com.osfans.trime.mneko.emotion.Mood
import com.osfans.trime.mneko.gate.GateReason
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.doubles.shouldBeLessThan
import io.kotest.matchers.shouldBe

class MnekoCommitterTest :
    BehaviorSpec({
        val config = TestFixtures.config()

        fun confirm(
            text: String,
            context: MnekoContext = TestFixtures.context(),
            trigger: MnekoTrigger = MnekoTrigger.ENTER,
            cursorIndex: Int = text.length,
            cfg: MnekoConfig = config,
            model: EmotionModel? = null,
        ): Pair<String, MnekoOutcome> {
            val sink = FakeTextSink(text, cursorIndex)
            val committer = TestFixtures.committer(cfg, model = model)
            committer.onContextUpdated(context)
            committer.onTextCommitted(text)
            val outcome = committer.confirm(trigger, sink)
            return sink.snapshot() to outcome
        }

        Given("情绪上屏（§8.1 用例 1-4）") {
            Then("会议长句 -> tired") {
                confirm("今天的会议真的好长。").first shouldBe "今天的会议真的好长喵 (－_－) zzZ。"
            }
            Then("好耶 + 三个感叹号") {
                confirm("真的好耶！！！").first shouldBe "真的好耶喵 (＾▽＾)！！！"
            }
            Then("撒娇 + 波浪号") {
                confirm("我要抱抱好不好嘛～").first shouldBe "我要抱抱好不好嘛喵 (｡･ω･｡)～"
            }
            Then("烦死了 -> angry") {
                confirm("烦死了。").first shouldBe "烦死了喵 (￣^￣)。"
            }
        }

        Given("内置模型主导") {
            val model = TinyEmotionModel.load()
            val cfg = config.copy(emotion = config.emotion.copy(model = TinyEmotionModel.config()))
            Then("模型细分类可以覆盖规则") {
                val (text, outcome) = confirm("今天真好", cfg = cfg, model = model)
                outcome.applied shouldBe true
                text shouldBe "今天真好喵 (＾▽＾)"
            }
            Then("模型 neutral 不得覆盖高置信规则") {
                val (text, outcome) = confirm("烦死了。", cfg = cfg, model = model)
                outcome.applied shouldBe true
                text shouldBe "烦死了喵 (￣^￣)。"
            }
        }

        Given("闸门拦截（用例 5-14）") {
            Then("省略号句") {
                val (text, outcome) = confirm("...")
                text shouldBe "..."
                outcome.applied shouldBe false
            }
            Then("英文句") {
                confirm("hello world").first shouldBe "hello world"
            }
            Then("密码框") {
                val ctx =
                    TestFixtures.context(
                        inputType =
                            AndroidInputTypes.TYPE_CLASS_TEXT or AndroidInputTypes.TYPE_TEXT_VARIATION_PASSWORD,
                    )
                val (text, outcome) = confirm("今天好累", ctx)
                text shouldBe "今天好累"
                outcome.reason shouldBe GateReason.PASSWORD
            }
            Then("搜索框") {
                val ctx = TestFixtures.context(imeOptions = AndroidInputTypes.IME_ACTION_SEARCH)
                val (text, outcome) = confirm("今天好累", ctx)
                text shouldBe "今天好累"
                outcome.reason shouldBe GateReason.SEARCH
            }
            Then("已含喵") {
                confirm("今天好累喵").first shouldBe "今天好累喵"
            }
            Then("超过 60 字") {
                val long = "今天".repeat(31) + "。"
                confirm(long).first shouldBe long
            }
            Then("代码类应用") {
                val ctx = TestFixtures.context(packageName = "com.termux")
                confirm("今天好累", ctx).first shouldBe "今天好累"
            }
            Then("纯数字") {
                confirm("1+1=2").first shouldBe "1+1=2"
            }
        }

        Given("幂等（用例 10 / 19）") {
            Then("同一句连续两次确认只追加一次") {
                val sink = FakeTextSink("今天好累。")
                val committer = TestFixtures.committer(config)
                committer.onTextCommitted("今天好累。")
                committer.confirm(MnekoTrigger.ENTER, sink) shouldBe MnekoOutcome(true, GateReason.ALLOWED)
                val afterFirst = sink.snapshot()
                val second = committer.confirm(MnekoTrigger.ENTER, sink)
                second.applied shouldBe false
                sink.snapshot() shouldBe afterFirst
            }
        }

        Given("连续两句（用例 16）") {
            Then("第二句不包含上一句及其颜文字") {
                val sink = FakeTextSink("今天好累。")
                val committer = TestFixtures.committer(config)
                committer.onTextCommitted("今天好累。")
                committer.confirm(MnekoTrigger.ENTER, sink)
                sink.commitText("烦死了。")
                committer.onTextCommitted("烦死了。")
                committer.confirm(MnekoTrigger.ENTER, sink)
                sink.snapshot() shouldBe "今天好累喵 (－_－) zzZ。烦死了喵 (￣^￣)。"
            }
        }

        Given("多行输入框（用例 17）") {
            Then("ENTER 在换行/发送前先结算，避免回车后发不出后缀") {
                val ctx =
                    TestFixtures.context(
                        inputType =
                            AndroidInputTypes.TYPE_CLASS_TEXT or AndroidInputTypes.TYPE_TEXT_FLAG_MULTI_LINE,
                    )
                val sink = FakeTextSink("今天好累")
                val committer = TestFixtures.committer(config)
                committer.onContextUpdated(ctx)
                committer.onTextCommitted("今天好累")
                val enter = committer.confirm(MnekoTrigger.ENTER, sink)
                enter.applied shouldBe true
                sink.snapshot() shouldBe "今天好累喵 (－_－) zzZ"
            }
            Then("空行回车不追加") {
                val ctx =
                    TestFixtures.context(
                        inputType =
                            AndroidInputTypes.TYPE_CLASS_TEXT or AndroidInputTypes.TYPE_TEXT_FLAG_MULTI_LINE,
                    )
                val sink = FakeTextSink("今天好累喵 (－_－) zzZ\n")
                val committer = TestFixtures.committer(config)
                committer.onContextUpdated(ctx)
                val enter = committer.confirm(MnekoTrigger.ENTER, sink)
                enter.applied shouldBe false
                enter.reason shouldBe GateReason.EMPTY_SENTENCE
            }
            Then("收起键盘（finishingInput=false）也追加") {
                val ctx =
                    TestFixtures.context(
                        inputType =
                            AndroidInputTypes.TYPE_CLASS_TEXT or AndroidInputTypes.TYPE_TEXT_FLAG_MULTI_LINE,
                    )
                val sink = FakeTextSink("今天好累")
                val committer = TestFixtures.committer(config)
                committer.onContextUpdated(ctx)
                committer.onTextCommitted("今天好累")
                val hide = committer.confirm(MnekoTrigger.KEYBOARD_HIDE, sink)
                hide.applied shouldBe true
                sink.snapshot() shouldBe "今天好累喵 (－_－) zzZ"
            }
        }

        Given("短句与清空后重输") {
            Then("单字也能追加") {
                confirm("累").first shouldBe "累喵 (－_－) zzZ"
            }
            Then("两字也能追加") {
                confirm("爱你").first shouldBe "爱你喵 (づ￣ ³￣)づ"
            }
            Then("应用清空输入框后重新输入同一句仍追加") {
                val first = FakeTextSink("今天好累")
                val committer = TestFixtures.committer(config)
                committer.onTextCommitted("今天好累")
                committer.confirm(MnekoTrigger.ENTER, first).applied shouldBe true
                // 发送后宿主清空输入框，用户又输入了同一句
                val second = FakeTextSink("今天好累")
                committer.onTextCommitted("今天好累")
                val again = committer.confirm(MnekoTrigger.IDLE_FALLBACK, second)
                again.applied shouldBe true
                second.snapshot() shouldBe "今天好累喵 (－_－) zzZ"
            }
        }

        Given("幂等") {
            Then("文本一个字都没变时，跨去重窗口也不重复追加") {
                var now = 0L
                val sink = FakeTextSink("今天好累。")
                val committer =
                    MnekoCommitter(config, clock = { now }).also {
                        it.onEditorStarted()
                        it.onContextUpdated(TestFixtures.context())
                    }
                committer.onTextCommitted("今天好累。")
                committer.confirm(MnekoTrigger.ENTER, sink).applied shouldBe true
                val appliedText = sink.snapshot()
                now += 60_000_000_000L
                val again = committer.confirm(MnekoTrigger.KEYBOARD_HIDE, sink)
                again.applied shouldBe false
                again.reason shouldBe GateReason.DUPLICATE
                sink.snapshot() shouldBe appliedText
            }
            Then("光标落在已插入后缀内部时不重复追加") {
                val sink = FakeTextSink("今天好累")
                val committer = TestFixtures.committer(config)
                committer.onTextCommitted("今天好累")
                committer.confirm(MnekoTrigger.ENTER, sink).applied shouldBe true
                val appliedText = sink.snapshot()
                sink.cursor = appliedText.length - 3
                val again = committer.confirm(MnekoTrigger.ENTER, sink)
                again.applied shouldBe false
                again.reason shouldBe GateReason.DUPLICATE
                sink.snapshot() shouldBe appliedText
            }
        }

        Given("输入停顿兜底") {
            Then("没有句末标点、多行输入框也能追加") {
                val ctx =
                    TestFixtures.context(
                        inputType =
                            AndroidInputTypes.TYPE_CLASS_TEXT or AndroidInputTypes.TYPE_TEXT_FLAG_MULTI_LINE,
                    )
                val sink = FakeTextSink("今天好累")
                val committer = TestFixtures.committer(config)
                committer.onContextUpdated(ctx)
                committer.onTextCommitted("今天好累")
                val outcome = committer.confirm(MnekoTrigger.IDLE_FALLBACK, sink)
                outcome.applied shouldBe true
                sink.snapshot() shouldBe "今天好累喵 (－_－) zzZ"
            }
        }

        Given("语音输入") {
            Then("多行输入框也立即追加") {
                val ctx =
                    TestFixtures.context(
                        inputType =
                            AndroidInputTypes.TYPE_CLASS_TEXT or AndroidInputTypes.TYPE_TEXT_FLAG_MULTI_LINE,
                    )
                val sink = FakeTextSink("今天好累")
                val committer = TestFixtures.committer(config)
                committer.onContextUpdated(ctx)
                committer.onTextCommitted("今天好累")
                val outcome = committer.confirm(MnekoTrigger.VOICE_INPUT, sink)
                outcome.applied shouldBe true
                sink.snapshot() shouldBe "今天好累喵 (－_－) zzZ"
            }
            Then("同一句在新字段不重复追加") {
                val sink = FakeTextSink("今天好累。")
                val committer = TestFixtures.committer(config)
                committer.onTextCommitted("今天好累。")
                committer.confirm(MnekoTrigger.ENTER, sink).applied shouldBe true
                val afterFirst = sink.snapshot()
                committer.onEditorStarted()
                // A new editor must supply its own context. It has not received a new commit.
                committer.onContextUpdated(TestFixtures.context())
                val second = committer.confirm(MnekoTrigger.KEYBOARD_HIDE, sink)
                second.applied shouldBe false
                second.reason shouldBe GateReason.DUPLICATE
                sink.snapshot() shouldBe afterFirst
            }
        }

        Given("光标位于句中（用例 18）") {
            Then("只处理光标前的句子") {
                val (text, outcome) =
                    confirm("今天的会议真的好长。明天早起。", cursorIndex = 9)
                outcome.applied shouldBe true
                text shouldBe "今天的会议真的好长喵 (－_－) zzZ。明天早起。"
            }
        }

        Given("独立情绪识别与安全追加") {
            Then("开心句能独立识别") {
                val (text, outcome) = confirm("我好开心啊")
                outcome.applied shouldBe true
                text shouldBe "我好开心啊喵 (＾▽＾)"
            }
            Then("模糊天气表达只显示候选，不自动追加") {
                val sentence = "今天太阳好大，要晒死我了"
                val (text, outcome) = confirm(sentence)
                text shouldBe sentence
                outcome.applied shouldBe false
                outcome.reason shouldBe GateReason.NEEDS_CONFIRMATION
            }
            Then("普通中性句保持原文") {
                val sentence = "我今天过生日"
                val (text, outcome) = confirm(sentence)
                text shouldBe sentence
                outcome.applied shouldBe false
                outcome.reason shouldBe GateReason.NO_EMOTION
            }
            Then("问句、丧亲内容、反讽和已有表情不做任何追加") {
                val cases = listOf(
                    "你开心吗？",
                    "我母亲去世了",
                    "真开心啊，又要加班了",
                    "我好开心 (＾▽＾)",
                )
                cases.forEach { sentence ->
                    val (text, outcome) = confirm(sentence)
                    text shouldBe sentence
                    outcome.applied shouldBe false
                    outcome.reason shouldBe GateReason.SUPPRESSED_CONTENT
                }
            }
        }

        Given("猫猫实时预览与单句纠正") {
            Then("预览只使用当前句，纠正仅对这一句生效") {
                val committer = TestFixtures.committer(config)
                committer.previewMood("我好开心啊") shouldBe Mood.HAPPY
                committer.previewMood("今天太阳好大，要晒死我了") shouldBe Mood.SPEECHLESS
                committer.setMoodOverride("我好开心啊", Mood.SPEECHLESS) shouldBe true
                committer.previewMood("我好开心啊") shouldBe Mood.SPEECHLESS
                committer.onTextCommitted("我好开心啊")
                val sink = FakeTextSink("我好开心啊")
                val outcome = committer.confirm(MnekoTrigger.ENTER, sink)
                outcome.applied shouldBe true
                sink.snapshot().contains("￣▽￣") shouldBe true
            }
            Then("明确选择情绪可以覆盖低置信提示") {
                val committer = TestFixtures.committer(config)
                committer.setMoodOverride("今天太阳好大，要晒死我了", Mood.SPEECHLESS) shouldBe true
                val sink = FakeTextSink("今天太阳好大，要晒死我了")
                committer.onTextCommitted("今天太阳好大，要晒死我了")
                committer.confirm(MnekoTrigger.ENTER, sink).applied shouldBe true
                sink.snapshot().contains("￣▽￣") shouldBe true
            }
            Then("选择不加会保留用户原句") {
                val committer = TestFixtures.committer(config)
                val sentence = "我好开心啊"
                committer.setMoodOverride(sentence, null) shouldBe true
                val sink = FakeTextSink(sentence)
                committer.onTextCommitted(sentence)
                val outcome = committer.confirm(MnekoTrigger.ENTER, sink)
                sink.snapshot() shouldBe sentence
                outcome.applied shouldBe false
                outcome.reason shouldBe GateReason.USER_SKIPPED
            }
            Then("敏感内容不能通过手动纠正绕过安全闸门") {
                val committer = TestFixtures.committer(config)
                committer.setMoodOverride("我母亲去世了", Mood.HAPPY) shouldBe false
            }
        }

        Given("颜文字条目缺失（用例 15）") {
            Then("只加喵且不抛异常") {
                val cfg = config.copy(kaomoji = config.kaomoji + ("happy" to emptyList()))
                confirm("真的好耶！！！", cfg = cfg).first shouldBe "真的好耶喵！！！"
            }
        }

        Given("粘贴") {
            Then("光标跳变超过阈值时跳过") {
                val sink = FakeTextSink("今天好累。")
                val committer = TestFixtures.committer(config)
                committer.onTextCommitted("今天好累。")
                committer.confirm(MnekoTrigger.ENTER, sink)
                sink.commitText("这是一段粘贴进来的很长文字")
                val outcome = committer.confirm(MnekoTrigger.ENTER, sink)
                outcome.applied shouldBe false
                outcome.reason shouldBe GateReason.PASTE
            }
        }

        Given("禁用态") {
            Then("完全透传，不改变文本") {
                val cfg = config.copy(enabled = false)
                val (text, outcome) = confirm("今天好累。", cfg = cfg)
                text shouldBe "今天好累。"
                outcome.reason shouldBe GateReason.DISABLED
            }
        }

        Given("规则引擎性能预算") {
            Then("200 次判定 P95 小于 20ms") {
                val engine = com.osfans.trime.mneko.emotion.EmotionEngine(config.emotion)
                val samples = LongArray(200)
                repeat(200) { i ->
                    val start = System.nanoTime()
                    engine.evaluate("今天的会议真的好长", "。")
                    samples[i] = System.nanoTime() - start
                }
                samples.sort()
                val p95Ms = samples[189] / 1_000_000.0
                p95Ms shouldBeLessThan 20.0
            }
        }
    })
