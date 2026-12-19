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
import java.lang.System.nanoTime

enum class MnekoTrigger {
    ENTER,
    FINISH_INPUT,
    /** 键盘收起（finishingInput=false）也视为说完一句。 */
    KEYBOARD_HIDE,
    TERMINAL_FALLBACK,
    /** 停止输入一段时间后自动结算（不依赖句末标点）。 */
    IDLE_FALLBACK,
    /** 语音输入（仅本轮有效的离线识别结果）。 */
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
    private val kaomojiPools: Map<String, KaomojiPool> = KaomojiLibrary.curatedOnly(config.kaomoji),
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
    private val emotionFusion =
        EmotionFusion(
            model,
            config.emotion.model,
            preprocessor,
            config.emotion.neutralMaxConfidence,
            config.emotion.kaomojiMinConfidence,
        )
    private val selector = KaomojiSelector(kaomojiPools, config.kaomojiSelection)
    private val injector = TextInjector()

    private var context: MnekoContext? = null
    private var expectedCursorLength: Int = UNKNOWN_LENGTH

    private var pending = false
    private var manualMoodOverride: Pair<String, Mood?>? = null
    var suspended = false
        private set

    fun onEditorStarted() {
        onEditorFinished()
        suspended = false
    }

    fun onContextUpdated(context: MnekoContext) {
        this.context = context
    }

    fun canRead(context: MnekoContext) = !suspended && gate.beforeRead(context, config).allowed

    fun onTextCommitted(text: String) {
        pending = text.isNotBlank()
        if (expectedCursorLength >= 0) expectedCursorLength += text.length
    }

    fun previewMood(beforeCursor: String): Mood? {
        val extracted = tracker.extract(beforeCursor) ?: return null
        val sentence = tracker.normalize(extracted.sentence)
        if (sentence.isBlank() || preprocessor.shouldSuppressAutoAppend(sentence)) return null
        manualMoodOverride?.let { override ->
            if (override.first == sentence) return override.second
            manualMoodOverride = null
        }
        val start = clock()
        val rules = emotionEngine.evaluate(sentence, extracted.terminal)
        val emotion = emotionFusion.evaluate(sentence, rules)
        val budget = if (emotionFusion.usesModel) EmotionEngine.MODEL_BUDGET_MS else EmotionEngine.BUDGET_MS
        if (EmotionEngine.budgetExceeded(clock() - start, budget)) return null
        return resolveMood(emotion).takeUnless { it.isNeutral }
    }

    fun setMoodOverride(beforeCursor: String, mood: Mood?): Boolean {
        val extracted = tracker.extract(beforeCursor) ?: return false
        val sentence = tracker.normalize(extracted.sentence)
        if (sentence.isBlank() || preprocessor.shouldSuppressAutoAppend(sentence)) return false
        manualMoodOverride = sentence to mood
        return true
    }

    fun onEditorFinished() {
        tracker.reset()
        pending = false
        context = null
        expectedCursorLength = UNKNOWN_LENGTH
        manualMoodOverride = null
    }

    fun confirm(
        trigger: MnekoTrigger,
        sink: CommitSink,
        expected: EditorSnapshot? = null,
    ): MnekoOutcome {
        val armed = pending
        pending = false
        val ctx = context ?: return MnekoOutcome(false, GateReason.DISABLED)
        if (suspended || trigger == MnekoTrigger.FINISH_INPUT) return MnekoOutcome(false, GateReason.DISABLED)
        val editor = gate.beforeRead(ctx, config)
        if (!editor.allowed) return MnekoOutcome(false, editor.reason)
        val snapshot = runCatching { sink.read(config.maxScanChars) }.getOrNull()
            ?: return MnekoOutcome(false, GateReason.EMPTY_SENTENCE)
        val before = snapshot.before
        if (before.isBlank() || (expected != null && snapshot != expected)) {
            expectedCursorLength = UNKNOWN_LENGTH
            return MnekoOutcome(false, GateReason.EMPTY_SENTENCE)
        }
        val previous = expectedCursorLength
        expectedCursorLength = snapshot.cursor
        if (previous >= 0 && snapshot.cursor - previous > config.pasteBurstChars && expected == null) {
            return MnekoOutcome(false, GateReason.PASTE)
        }
        val suffixBefore = tracker.injectedSuffix
        if (suffixBefore.isNotEmpty() && before.trimEnd { it in config.terminalChars }.endsWith(suffixBefore)) {
            return MnekoOutcome(false, GateReason.DUPLICATE)
        }
        val extracted = tracker.extract(before) ?: return MnekoOutcome(false, GateReason.EMPTY_SENTENCE)
        val normalized = tracker.normalize(extracted.sentence)
        if (normalized.isBlank()) return MnekoOutcome(false, GateReason.EMPTY_SENTENCE)
        if (!armed) return MnekoOutcome(false, GateReason.DUPLICATE)
        val gateResult = gate.shouldApply(ctx, normalized, config)
        if (!gateResult.allowed) return MnekoOutcome(false, gateResult.reason)
        if (preprocessor.shouldSuppressAutoAppend(normalized)) {
            manualMoodOverride = null
            return MnekoOutcome(false, GateReason.SUPPRESSED_CONTENT)
        }

        val manual = manualMoodOverride?.takeIf { it.first == normalized }
        manualMoodOverride = null
        if (manual != null && manual.second == null) return MnekoOutcome(false, GateReason.USER_SKIPPED)

        val mood =
            if (manual != null) {
                manual.second ?: return MnekoOutcome(false, GateReason.USER_SKIPPED)
            } else {
                val start = clock()
                val rules = emotionEngine.evaluate(normalized, extracted.terminal)
                val emotion = emotionFusion.evaluate(normalized, rules)
                val elapsed = clock() - start
                val budget = if (emotionFusion.usesModel) EmotionEngine.MODEL_BUDGET_MS else EmotionEngine.BUDGET_MS
                if (EmotionEngine.budgetExceeded(elapsed, budget)) {
                    return MnekoOutcome(false, GateReason.TIME_BUDGET)
                }
                if (preprocessor.requiresUserConfirmation(normalized)) {
                    return MnekoOutcome(false, GateReason.NEEDS_CONFIRMATION)
                }
                if (emotion.label == Emotion.NEUTRAL) {
                    return MnekoOutcome(false, GateReason.NO_EMOTION)
                }
                if (emotion.confidence < config.emotion.kaomojiMinConfidence) {
                    return MnekoOutcome(false, GateReason.LOW_CONFIDENCE)
                }
                resolveMood(emotion).takeUnless { it.isNeutral }
                    ?: return MnekoOutcome(false, GateReason.NO_EMOTION)
            }

        val kaomoji = selector.select(mood) ?: ""

        val meowCore =
            if (kaomoji.isEmpty()) {
                config.meowToken
            } else {
                config.meowToken + config.separator + kaomoji
            }

        val outcome = injector.inject(
            sink, extracted.terminal, meowCore, config.separator, config.insertMode, config.maxScanChars, snapshot,
        )
        if (outcome.result == InjectResult.UNCERTAIN) suspended = true
        val suffix = outcome.insertedSuffix
        if (outcome.result == InjectResult.ABORTED || suffix == null) {
            return MnekoOutcome(false, GateReason.INJECT_FAILED)
        }

        tracker.markApplied(suffix)
        if (expectedCursorLength >= 0) expectedCursorLength += outcome.cursorAdvance
        return MnekoOutcome(true, GateReason.ALLOWED)
    }

    private fun resolveMood(emotion: EmotionResult): Mood =
        when {
            emotion.label == Emotion.NEUTRAL -> Mood.NEUTRAL
            emotion.source == EmotionSource.MODEL -> emotion.mood
            emotion.confidence >= config.emotion.kaomojiMinConfidence -> emotion.mood
            emotion.confidence >= config.emotion.neutralMaxConfidence ->
                Mood.fromConfig(emotion.label.configName) ?: emotion.mood
            else -> Mood.NEUTRAL
        }

    private companion object {
        const val UNKNOWN_LENGTH = -1
    }
}
