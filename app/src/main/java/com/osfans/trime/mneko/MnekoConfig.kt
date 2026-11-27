/*
 * SPDX-FileCopyrightText: 2025 Mneko contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.osfans.trime.mneko

import com.osfans.trime.mneko.emotion.Emotion
import com.osfans.trime.mneko.emotion.Mood
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.InputStream

/**
 * 唯一配置源：assets/mneko/mneko_config.json。
 *
 * 代码内不保存任何阈值默认值：反序列化失败或关键值非法时整功能禁用，
 * 以保证“同一语义值在代码中只出现一次”的硬性约束。
 */
@Serializable
data class MnekoConfig(
    val version: Int,
    val enabled: Boolean,
    @SerialName("debug_log") val debugLog: Boolean,
    @SerialName("meow_token") val meowToken: String,
    val separator: String,
    @SerialName("insert_mode") val insertMode: InsertMode,
    @SerialName("terminal_chars") val terminalChars: String,
    @SerialName("terminal_max_chars") val terminalMaxChars: Int,
    @SerialName("max_scan_chars") val maxScanChars: Int,
    @SerialName("max_sentence_chars") val maxSentenceChars: Int,
    @SerialName("min_cjk_chars") val minCjkChars: Int,
    @SerialName("min_cjk_ratio") val minCjkRatio: Double,
    @SerialName("paste_burst_chars") val pasteBurstChars: Int,
    @SerialName("terminal_fallback_ms") val terminalFallbackMs: Long,
    @SerialName("idle_fallback_ms") val idleFallbackMs: Long,
    @SerialName("recent_applied_ttl_ms") val recentAppliedTtlMs: Long,
    @SerialName("recent_applied_limit") val recentAppliedLimit: Int,
    val voice: VoiceConfig,
    @SerialName("allow_in_search") val allowInSearch: Boolean,
    @SerialName("blocked_packages") val blockedPackages: List<String>,
    val gate: GateConfig,
    val emotion: EmotionConfig,
    @SerialName("kaomoji_library") val kaomojiLibrary: KaomojiLibraryConfig,
    val kaomoji: Map<String, List<String>>,
)

/** 内置颜文字材料库：assets 下的分类清单，加载时按 app_emotion 归并进 8 类情绪。 */
@Serializable
data class KaomojiLibraryConfig(
    val enabled: Boolean,
    @SerialName("index_asset") val indexAsset: String,
)

/** 语音输入：端侧离线识别参数与外部语音回填追加。 */
@Serializable
data class VoiceConfig(
    val enabled: Boolean,
    @SerialName("return_append_delay_ms") val returnAppendDelayMs: Long,
    @SerialName("result_max_chars") val resultMaxChars: Int,
    @SerialName("record_max_ms") val recordMaxMs: Long,
)

@Serializable
enum class InsertMode {
    @SerialName("before_terminal")
    BEFORE_TERMINAL,

    @SerialName("after_terminal")
    AFTER_TERMINAL,
}

@Serializable
data class GateConfig(
    @SerialName("command_prefix_chars") val commandPrefixChars: String,
    @SerialName("mention_pattern") val mentionPattern: String,
)

@Serializable
data class EmotionConfig(
    @SerialName("kaomoji_min_confidence") val kaomojiMinConfidence: Double,
    @SerialName("neutral_max_confidence") val neutralMaxConfidence: Double,
    val weights: EmotionWeights,
    val interjections: List<String>,
    val lexicon: List<LexiconEntry>,
    val intensifiers: List<String>,
    /** 否定与转述的共享前置层参数。 */
    val modifiers: EmotionModifierConfig,
    @SerialName("topic_words") val topicWords: List<LexiconEntry>,
    @SerialName("english_patterns") val englishPatterns: List<LexiconEntry>,
    /** 内置字符 n-gram 情绪模型；缺省或关闭时只用规则。 */
    val model: EmotionModelConfig? = null,
)

/**
 * 否定与转述检测参数，规则与模型共用同一份。
 *
 * [negators] 是否定词/词组；[nonNegationPhrases] 是含否定字但语义非否定的固定表达，
 * 判定时与 [negators] 一起参与最长匹配，命中后者不算否定。
 * [substringExclusions] 是会被误当成情绪词的短语（例如“麻烦”里的“烦”），匹配前按等长占位屏蔽。
 */
@Serializable
data class EmotionModifierConfig(
    val negators: List<String>,
    @SerialName("non_negation_phrases") val nonNegationPhrases: List<String>,
    @SerialName("negation_scope_chars") val negationScopeChars: Int,
    @SerialName("quote_markers") val quoteMarkers: List<String>,
    @SerialName("substring_exclusions") val substringExclusions: List<String>,
)

/** 内置情绪模型：资产路径、完整性校验与模型主导阈值。 */
@Serializable
data class EmotionModelConfig(
    val enabled: Boolean,
    val asset: String,
    val sha256: String,
    @SerialName("min_confidence") val minConfidence: Double,
    @SerialName("min_margin") val minMargin: Double,
)

@Serializable
data class EmotionWeights(
    @SerialName("question_punct") val questionPunct: Double,
    @SerialName("exclamation_punct") val exclamationPunct: Double,
    @SerialName("ellipsis_punct") val ellipsisPunct: Double,
    @SerialName("tilde_punct") val tildePunct: Double,
    @SerialName("repeated_exclamation_intensity") val repeatedExclamationIntensity: Double,
    @SerialName("repeated_exclamation_cap") val repeatedExclamationCap: Double,
    val interjection: Double,
    @SerialName("intensifier_intensity") val intensifierIntensity: Double,
    @SerialName("intensifier_top_bonus") val intensifierTopBonus: Double,
    @SerialName("repeat_char_emotion") val repeatCharEmotion: Double,
    @SerialName("repeat_char_intensity") val repeatCharIntensity: Double,
    @SerialName("repeat_char_min_run") val repeatCharMinRun: Int,
    @SerialName("short_sentence_max") val shortSentenceMax: Int,
    @SerialName("short_sentence_cute_bonus") val shortSentenceCuteBonus: Double,
    @SerialName("long_sentence_chars") val longSentenceChars: Int,
    @SerialName("long_sentence_confidence_factor") val longSentenceConfidenceFactor: Double,
)

@Serializable
data class LexiconEntry(
    val words: List<String>,
    val emotion: String,
    val weight: Double,
    /** 可选细类（love/shy/fear/pain 等），必须属于 [emotion] 对应的粗类。 */
    val mood: String? = null,
)

object MnekoConfigLoader {
    /** 提示词 §7：配置文件大小上限。 */
    const val MAX_CONFIG_BYTES: Int = 64 * 1024

    private val json =
        Json {
            ignoreUnknownKeys = false
            isLenient = false
        }

    fun load(input: InputStream): MnekoConfig? =
        try {
            val bytes = input.readBytes()
            if (bytes.size > MAX_CONFIG_BYTES) return null
            val config = json.decodeFromString(MnekoConfig.serializer(), bytes.toString(Charsets.UTF_8))
            if (validate(config).isEmpty()) config else null
        } catch (_: Throwable) {
            null
        }

    fun validate(config: MnekoConfig): List<String> {
        val errors = mutableListOf<String>()
        if (config.version <= 0) errors += "version"
        if (config.meowToken.isBlank()) errors += "meow_token"
        if (config.terminalChars.isEmpty()) errors += "terminal_chars"
        if (config.terminalMaxChars <= 0) errors += "terminal_max_chars"
        if (config.maxScanChars <= 0) errors += "max_scan_chars"
        if (config.maxSentenceChars <= 0) errors += "max_sentence_chars"
        if (config.minCjkChars < 0) errors += "min_cjk_chars"
        if (config.minCjkRatio !in 0.0..1.0) errors += "min_cjk_ratio"
        if (config.pasteBurstChars <= 0) errors += "paste_burst_chars"
        if (config.terminalFallbackMs <= 0) errors += "terminal_fallback_ms"
        if (config.idleFallbackMs <= 0) errors += "idle_fallback_ms"
        if (config.recentAppliedTtlMs <= 0) errors += "recent_applied_ttl_ms"
        if (config.recentAppliedLimit <= 0) errors += "recent_applied_limit"
        errors += validateVoice(config.voice)
        if (config.emotion.neutralMaxConfidence !in 0.0..1.0) errors += "neutral_max_confidence"
        if (config.emotion.kaomojiMinConfidence !in 0.0..1.0) errors += "kaomoji_min_confidence"
        if (config.emotion.kaomojiMinConfidence < config.emotion.neutralMaxConfidence) {
            errors += "threshold_order"
        }
        config.emotion.model?.let { errors += validateModel(it) }
        errors += validateModifiers(config.emotion.modifiers)
        if (config.kaomojiLibrary.enabled && config.kaomojiLibrary.indexAsset.isBlank()) {
            errors += "kaomoji_library_index_asset"
        }
        errors += validateKaomoji(config.kaomoji)
        errors += validateLexicon(config.emotion.lexicon)
        errors += validateLexicon(config.emotion.topicWords)
        errors += validateLexicon(config.emotion.englishPatterns)
        return errors
    }

    private fun validateVoice(voice: VoiceConfig): List<String> {
        val errors = mutableListOf<String>()
        if (voice.resultMaxChars <= 0) errors += "voice_result_max_chars"
        if (voice.returnAppendDelayMs < 0) errors += "voice_return_append_delay_ms"
        if (voice.recordMaxMs <= 0) errors += "voice_record_max_ms"
        return errors
    }

    private fun validateModel(model: EmotionModelConfig): List<String> {
        val errors = mutableListOf<String>()
        if (!model.enabled) return errors
        if (model.asset.isBlank()) errors += "model_asset"
        if (!MODEL_SHA256.matches(model.sha256)) errors += "model_sha256"
        if (model.minConfidence !in 0.0..1.0) errors += "model_min_confidence"
        if (model.minMargin !in 0.0..1.0) errors += "model_min_margin"
        if (model.minMargin >= model.minConfidence) errors += "model_threshold_order"
        return errors
    }

    private fun validateModifiers(modifiers: EmotionModifierConfig): List<String> {
        val errors = mutableListOf<String>()
        if (modifiers.negators.isEmpty()) errors += "modifier_negators"
        if (modifiers.negationScopeChars <= 0) errors += "modifier_negation_scope_chars"
        if (modifiers.quoteMarkers.isEmpty()) errors += "modifier_quote_markers"
        val phrases =
            modifiers.negators +
                modifiers.nonNegationPhrases +
                modifiers.quoteMarkers +
                modifiers.substringExclusions
        if (phrases.any { it.isBlank() }) errors += "modifier_blank_phrase"
        return errors
    }

    private fun validateKaomoji(kaomoji: Map<String, List<String>>): List<String> {
        val errors = mutableListOf<String>()
        val seen = mutableSetOf<String>()
        for ((emotion, variants) in kaomoji) {
            if (Mood.fromConfig(emotion) == null) errors += "kaomoji_emotion:$emotion"
            for (variant in variants) {
                if (variant.codePointCount(0, variant.length) > KaomojiRules.MAX_CODE_POINTS) {
                    errors += "kaomoji_too_long:$emotion"
                }
                if (variant.any { it == '\n' || it == '\t' }) errors += "kaomoji_control:$emotion"
                if (KaomojiRules.containsEmoji(variant)) errors += "kaomoji_emoji:$emotion"
                if (!seen.add(variant)) errors += "kaomoji_duplicate:$emotion"
            }
        }
        return errors
    }

    private fun validateLexicon(entries: List<LexiconEntry>): List<String> {
        val errors = mutableListOf<String>()
        for (entry in entries) {
            if (entry.words.isEmpty()) errors += "lexicon_words"
            val emotion = Emotion.fromConfig(entry.emotion)
            if (emotion == null) errors += "lexicon_emotion:${entry.emotion}"
            if (entry.weight < 0.0) errors += "lexicon_weight"
            entry.mood?.let { name ->
                val mood = Mood.fromConfig(name)
                if (mood == null) {
                    errors += "lexicon_mood:$name"
                } else if (emotion != null && mood.parent != emotion) {
                    errors += "lexicon_mood_parent:$name"
                }
            }
        }
        return errors
    }

    private val MODEL_SHA256 = Regex("^[0-9a-f]{64}$")
}
