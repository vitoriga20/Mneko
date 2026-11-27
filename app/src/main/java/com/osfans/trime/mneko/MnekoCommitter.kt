/*
 * SPDX-FileCopyrightText: 2025 Mneko contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.osfans.trime.mneko

import com.osfans.trime.mneko.emotion.Emotion
import com.osfans.trime.mneko.emotion.EmotionEngine
import com.osfans.trime.mneko.emotion.EmotionFusion
import com.osfans.trime.mneko.emotion.EmotionModel
import com.osfans.trime.mneko.emotion.EmotionPreprocessor
import com.osfans.trime.mneko.emotion.EmotionResult
import com.osfans.trime.mneko.emotion.EmotionSource
import com.osfans.trime.mneko.emotion.Mood
import com.osfans.trime.mneko.gate.ContextGate
import com.osfans.trime.mneko.gate.GateReason
import java.lang.Math.abs
import java.lang.System.nanoTime
import kotlin.math.min

enum class MnekoTrigger {
    ENTER,
    FINISH_INPUT,
    /** 键盘收起（finishingInput=false）也视为说完一句。 */
    KEYBOARD_HIDE,
    TERMINAL_FALLBACK,
    /** 停止输入一段时间后自动结算（不依赖句末标点）。 */
    IDLE_FALLBACK,
    /** 语音输入（系统识别结果或外部语音输入法回填后触发）。 */
    VOICE_INPUT,
}

data class MnekoOutcome(
    val applied: Boolean,
    val reason: GateReason,
)

/** 纯逻辑编排：确认 → 追踪 → 闸门 → 情绪 → 颜文字 → 注入。 */
class MnekoCommitter(
    private val config: MnekoConfig,
    private val model: EmotionModel? = null,
    private val clock: () -> Long = { nanoTime() },
) {
    private val tracker =
        SentenceTracker(
            terminalChars = config.terminalChars,
            terminalMaxChars = config.terminalMaxChars,
            maxScanChars = config.maxScanChars,
            meowToken = config.meowToken,
        )
    private val gate = ContextGate.createDefault(tracker)
    private val preprocessor = EmotionPreprocessor(config.emotion)
    private val emotionEngine = EmotionEngine(config.emotion, preprocessor)
    private val emotionFusion = EmotionFusion(model, config.emotion.model, preprocessor)
    private val selector = KaomojiSelector(config.kaomoji)
    private val injector = TextInjector()

    private var context: MnekoContext? = null
    private var expectedCursorLength: Int = UNKNOWN_LENGTH

    /** package + 归一化句子 → 最近一次应用时刻（毫秒），用于跨字段幂等。 */
    private val recentApplied = LinkedHashMap<Long, Long>()

    /** 最近一次成功追加后的光标前文本快照，用于“文本一个字都没变就不再追加”的精确幂等。 */
    private var appliedTail: String? = null
    private var appliedPackage: String? = null

    fun onEditorStarted(fieldInstanceId: Long) {
        tracker.reset(fieldInstanceId)
        expectedCursorLength = UNKNOWN_LENGTH
    }

    fun onContextUpdated(context: MnekoContext) {
        this.context = context
    }

    fun onTextCommitted(text: String) {
        tracker.appendCommit(text)
        if (expectedCursorLength >= 0) expectedCursorLength += text.length
    }

    fun onEditorFinished() {
        expectedCursorLength = UNKNOWN_LENGTH
    }

    fun confirm(
        trigger: MnekoTrigger,
        sink: CommitSink,
    ): MnekoOutcome {
        if (!config.enabled) return MnekoOutcome(false, GateReason.DISABLED)
        val ctx = context ?: return MnekoOutcome(false, GateReason.DISABLED)
        if (trigger == MnekoTrigger.ENTER && isMultiLine(ctx)) {
            return MnekoOutcome(false, GateReason.MULTI_LINE)
        }

        val expected = expectedCursorLength
        val readSize =
            if (expected >= 0) {
                expected + config.pasteBurstChars + config.terminalMaxChars + READ_EXTRA
            } else {
                config.maxScanChars + READ_EXTRA
            }
        val before = sink.getTextBeforeCursor(min(readSize, MAX_READ))
        val source =
            when {
                !before.isNullOrBlank() -> before
                else -> {
                    tracker.usesFallback = true
                    tracker.fallbackText()
                }
            }

        if (before != null) {
            if (expected >= 0 && abs(before.length - expected) > config.pasteBurstChars) {
                expectedCursorLength = before.length
                return MnekoOutcome(false, GateReason.PASTE)
            }
            expectedCursorLength = before.length
            val after =
                try {
                    sink.getTextAfterCursor(config.maxScanChars)
                } catch (_: Throwable) {
                    null
                }
            // 光标落在上一次插入的后缀内部（用户把光标点进了颜文字里）时，
            // 句子会被截断导致后缀剥离失败，这里直接判重。
            if (!after.isNullOrEmpty() && isCursorInsideAppliedTail(ctx, before, after)) {
                return MnekoOutcome(false, GateReason.DUPLICATE)
            }
        }

        val extracted = tracker.extract(source) ?: return MnekoOutcome(false, GateReason.EMPTY_SENTENCE)
        val normalized = tracker.normalize(extracted.sentence)
        if (normalized.isBlank()) return MnekoOutcome(false, GateReason.EMPTY_SENTENCE)

        val gateResult = gate.shouldApply(ctx, normalized, config)
        if (!gateResult.allowed) return MnekoOutcome(false, gateResult.reason)

        if (isUnchangedSinceApplied(ctx, sink)) return MnekoOutcome(false, GateReason.DUPLICATE)

        val key = tracker.keyOf(ctx.fieldInstanceId, normalized)
        if (tracker.hasPriorApplication(key)) return MnekoOutcome(false, GateReason.DUPLICATE)

        val sessionKey = recentKeyOf(ctx.packageName, normalized)
        if (isRecentDuplicate(sessionKey)) return MnekoOutcome(false, GateReason.DUPLICATE)

        val start = clock()
        val rules = emotionEngine.evaluate(normalized, extracted.terminal)
        val emotion = emotionFusion.evaluate(normalized, rules)
        val elapsed = clock() - start
        val budget = if (emotionFusion.usesModel) EmotionEngine.MODEL_BUDGET_MS else EmotionEngine.BUDGET_MS
        val mood = if (EmotionEngine.budgetExceeded(elapsed, budget)) Mood.NEUTRAL else resolveMood(emotion)

        val kaomoji = selector.select(mood, normalized) ?: ""

        val meowCore =
            if (kaomoji.isEmpty()) {
                config.meowToken
            } else {
                config.meowToken + config.separator + kaomoji
            }

        val outcome = injector.inject(sink, extracted.terminal, meowCore, config.separator, config.insertMode)
        val suffix = outcome.insertedSuffix
        if (outcome.result == InjectResult.ABORTED || suffix == null) {
            return MnekoOutcome(false, GateReason.INJECT_FAILED)
        }

        tracker.markApplied(key, suffix)
        recordRecent(sessionKey)
        snapshotAppliedTail(ctx, sink)
        if (expectedCursorLength >= 0) expectedCursorLength += outcome.cursorAdvance
        return MnekoOutcome(true, GateReason.ALLOWED)
    }

    /**
     * 颜文字路由：强信号用细类，弱信号降级到粗类同名细类，无信号用中性。
     *
     * 只要通过闸门就会给出一个颜文字，不再因为置信度不足而整条丢失；
     * 降级到粗类同名细类可避免弱证据下输出 love/shy/pain 这类强断言。
     */
    private fun resolveMood(emotion: EmotionResult): Mood =
        when {
            emotion.label == Emotion.NEUTRAL -> Mood.NEUTRAL
            emotion.source == EmotionSource.MODEL -> emotion.mood
            emotion.confidence >= config.emotion.kaomojiMinConfidence -> emotion.mood
            emotion.confidence >= config.emotion.neutralMaxConfidence ->
                Mood.fromConfig(emotion.label.configName) ?: emotion.mood
            else -> Mood.NEUTRAL
        }

    /** 光标是否落在上一次插入的后缀内部：before 的尾部 + after 的头部能拼出该后缀。 */
    private fun isCursorInsideAppliedTail(
        ctx: MnekoContext,
        before: String,
        after: String,
    ): Boolean {
        val tail = appliedTail ?: return false
        if (appliedPackage != ctx.packageName) return false
        val maxOverlap = minOf(tail.length - 1, before.length)
        for (overlap in 1..maxOverlap) {
            if (!before.endsWith(tail.substring(0, overlap))) continue
            val rest = tail.substring(overlap)
            if (after.length >= rest.length && after.startsWith(rest)) return true
        }
        return false
    }

    /** 追加后光标前文本与上次完全一致，说明用户没再输入，直接判重。 */
    private fun isUnchangedSinceApplied(
        ctx: MnekoContext,
        sink: CommitSink,
    ): Boolean {
        val tail = appliedTail ?: return false
        if (appliedPackage != ctx.packageName) return false
        val probe =
            try {
                sink.getTextBeforeCursor(tail.length)
            } catch (_: Throwable) {
                null
            } ?: return false
        return probe == tail
    }

    private fun snapshotAppliedTail(
        ctx: MnekoContext,
        sink: CommitSink,
    ) {
        appliedPackage = ctx.packageName
        val text =
            try {
                sink.getTextBeforeCursor(APPLIED_TAIL_CHARS)
            } catch (_: Throwable) {
                null
            }
        appliedTail = text?.takeLast(APPLIED_TAIL_CHARS)?.ifEmpty { null }
    }

    private fun isMultiLine(context: MnekoContext): Boolean =
        context.inputType and AndroidInputTypes.TYPE_TEXT_FLAG_MULTI_LINE != 0

    private fun recentKeyOf(
        packageName: String,
        normalizedSentence: String,
    ): Long = Hashing.crc32("$packageName\u0000$normalizedSentence")

    private fun isRecentDuplicate(sessionKey: Long): Boolean {
        val nowMs = clock() / NANOS_PER_MS
        recentApplied.entries.removeAll { nowMs - it.value > config.recentAppliedTtlMs }
        return recentApplied.containsKey(sessionKey)
    }

    private fun recordRecent(sessionKey: Long) {
        val nowMs = clock() / NANOS_PER_MS
        recentApplied.remove(sessionKey)
        recentApplied[sessionKey] = nowMs
        while (recentApplied.size > config.recentAppliedLimit) {
            val oldest = recentApplied.keys.firstOrNull() ?: break
            recentApplied.remove(oldest)
        }
    }

    private companion object {
        const val UNKNOWN_LENGTH = -1
        const val READ_EXTRA = 8
        const val MAX_READ = 8192
        const val APPLIED_TAIL_CHARS = 48
        const val NANOS_PER_MS = 1_000_000L
    }
}
