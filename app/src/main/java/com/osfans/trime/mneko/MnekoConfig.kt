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
    @SerialName("kaomoji_selection") val kaomojiSelection: KaomojiSelectionConfig,
    @SerialName("kaomoji_user") val kaomojiUser: KaomojiUserConfig,
    val kaomoji: Map<String, List<String>>,
)

/** 内置颜文字材料库：assets 下的分类清单，加载时按 app_emotion 归并进 8 类情绪。 */
@Serializable
data class KaomojiLibraryConfig(
    val enabled: Boolean,
    @SerialName("index_asset") val indexAsset: String,
)

/** 颜文字抽取策略：分层随机与最近去重，避免同一情绪反复出现同一条。 */
@Serializable
data class KaomojiSelectionConfig(
    /** 每个情绪记忆最近抽中的条数，抽新的一条时排除；0 表示不去重。 */
    @SerialName("avoid_recent") val avoidRecent: Int,
    /** 走精选层的概率，0 只抽材料库、1 只抽精选；某层为空时自动落到另一层。 */
    @SerialName("curated_weight") val curatedWeight: Double,
    /** 走「我的」层的概率，与精选层各自独立；两层之和不得超过 1。 */
    @SerialName("mine_weight") val mineWeight: Double,
)

/** 用户自定义颜文字的容量上限，防止覆盖层在 SharedPreferences 里无限膨胀。 */
@Serializable
data class KaomojiUserConfig(
    @SerialName("max_per_mood") val maxPerMood: Int,
    @SerialName("max_total") val maxTotal: Int,
    @SerialName("max_hidden") val maxHidden: Int,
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
    @SerialName("prompt_only_words") val promptOnlyWords: List<String> = emptyList(),
    val intensifiers: List<String>,
    /** 否定与转述的共享前置层参数。 */
    val modifiers: EmotionModifierConfig,
    @SerialName("topic_words") val topicWords: List<LexiconEntry>,
    @SerialName("english_patterns") val englishPatterns: List<LexiconEntry>,
    /** 内置字符 n-gram 情绪模型；缺省或关闭时只用规则。 */
    val model: EmotionModelConfig? = null,
    val safety: EmotionSafetyConfig,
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
data class EmotionSafetyConfig(
    @SerialName("protected_topics") val protectedTopics: List<String>,
    @SerialName("question_markers") val questionMarkers: List<String>,
    @SerialName("self_person_markers") val selfPersonMarkers: List<String>,
    @SerialName("other_person_markers") val otherPersonMarkers: List<String>,
    @SerialName("subject_scope_chars") val subjectScopeChars: Int,
    @SerialName("irony_markers") val ironyMarkers: List<String>,
    @SerialName("irony_positive_markers") val ironyPositiveMarkers: List<String>,
    @SerialName("irony_negative_markers") val ironyNegativeMarkers: List<String>,
    @SerialName("irony_contrast_markers") val ironyContrastMarkers: List<String>,
)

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
    /** 出厂配置路径：运行时加载与设置页默认值共用同一个常量。 */
    const val DEFAULT_ASSET: String = "mneko/mneko_config.json"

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
        errors += validateSafety(config.emotion.safety)
        if (config.kaomojiLibrary.enabled && config.kaomojiLibrary.indexAsset.isBlank()) {
            errors += "kaomoji_library_index_asset"
        }
        if (config.kaomojiSelection.avoidRecent < 0) {
            errors += "kaomoji_selection_avoid_recent"
        }
        if (config.kaomojiSelection.curatedWeight !in 0.0..1.0) {
            errors += "kaomoji_selection_curated_weight"
        }
        if (config.kaomojiSelection.mineWeight !in 0.0..1.0) {
            errors += "kaomoji_selection_mine_weight"
        }
        if (config.kaomojiSelection.curatedWeight + config.kaomojiSelection.mineWeight > 1.0) {
            errors += "kaomoji_selection_weight_sum"
        }
        if (config.kaomojiUser.maxPerMood <= 0) errors += "kaomoji_user_max_per_mood"
        if (config.kaomojiUser.maxTotal < config.kaomojiUser.maxPerMood) {
            errors += "kaomoji_user_max_total"
        }
        if (config.kaomojiUser.maxHidden <= 0) errors += "kaomoji_user_max_hidden"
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

    private fun validateSafety(safety: EmotionSafetyConfig): List<String> {
        val errors = mutableListOf<String>()
        if (safety.protectedTopics.isEmpty()) errors += "safety_protected_topics"
        if (safety.questionMarkers.isEmpty()) errors += "safety_question_markers"
        if (safety.selfPersonMarkers.isEmpty()) errors += "safety_self_person_markers"
        if (safety.otherPersonMarkers.isEmpty()) errors += "safety_other_person_markers"
        if (safety.subjectScopeChars <= 0) errors += "safety_subject_scope_chars"
        val phrases =
            safety.protectedTopics + safety.questionMarkers + safety.selfPersonMarkers +
                safety.otherPersonMarkers + safety.ironyMarkers + safety.ironyPositiveMarkers +
                safety.ironyNegativeMarkers + safety.ironyContrastMarkers
        if (phrases.any { it.isBlank() }) errors += "safety_blank_phrase"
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
