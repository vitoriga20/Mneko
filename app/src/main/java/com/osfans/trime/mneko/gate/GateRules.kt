/*
 * SPDX-FileCopyrightText: 2025 Mneko contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.osfans.trime.mneko.gate

import com.osfans.trime.mneko.AndroidInputTypes
import com.osfans.trime.mneko.MnekoConfig
import com.osfans.trime.mneko.MnekoContext
import com.osfans.trime.mneko.SentenceTracker
import java.util.regex.Pattern

/** 硬 DENY：密码/隐私变体、URI、邮箱、纯数字、电话。 */
class SecurityVariantRule : GateRule {
    override fun evaluate(
        context: MnekoContext,
        sentence: String,
        config: MnekoConfig,
    ): GateReason? {
        val cls = context.inputType and AndroidInputTypes.TYPE_MASK_CLASS
        val variation = context.inputType and AndroidInputTypes.TYPE_MASK_VARIATION
        if (cls == AndroidInputTypes.TYPE_CLASS_NUMBER) {
            return if (variation == AndroidInputTypes.TYPE_NUMBER_VARIATION_PASSWORD) {
                GateReason.PASSWORD
            } else {
                GateReason.NUMBER_ONLY
            }
        }
        if (cls == AndroidInputTypes.TYPE_CLASS_PHONE) return GateReason.PHONE
        if (cls != AndroidInputTypes.TYPE_CLASS_TEXT) return null
        return when (variation) {
            AndroidInputTypes.TYPE_TEXT_VARIATION_PASSWORD,
            AndroidInputTypes.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD,
            AndroidInputTypes.TYPE_TEXT_VARIATION_WEB_PASSWORD,
            -> GateReason.PASSWORD

            AndroidInputTypes.TYPE_TEXT_VARIATION_URI -> GateReason.URI
            AndroidInputTypes.TYPE_TEXT_VARIATION_EMAIL_ADDRESS,
            AndroidInputTypes.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS,
            -> GateReason.EMAIL

            else -> null
        }
    }
}

/** 硬 DENY：代码类应用。 */
class BlockedPackageRule : GateRule {
    override fun evaluate(
        context: MnekoContext,
        sentence: String,
        config: MnekoConfig,
    ): GateReason? = if (config.blockedPackages.any { it == context.packageName }) GateReason.BLOCKED_PACKAGE else null
}

/** 硬 DENY：Rime ascii 直通态。 */
class AsciiModeRule : GateRule {
    override fun evaluate(
        context: MnekoContext,
        sentence: String,
        config: MnekoConfig,
    ): GateReason? = if (context.asciiMode) GateReason.ASCII_MODE else null
}

/** 软 DENY：搜索框。 */
class SearchActionRule : GateRule {
    override fun evaluate(
        context: MnekoContext,
        sentence: String,
        config: MnekoConfig,
    ): GateReason? {
        val action = context.imeOptions and AndroidInputTypes.IME_MASK_ACTION
        return if (action == AndroidInputTypes.IME_ACTION_SEARCH && !config.allowInSearch) GateReason.SEARCH else null
    }
}

/** 软 DENY：单字符即时上屏。 */
class SingleCharRule : GateRule {
    override fun evaluate(
        context: MnekoContext,
        sentence: String,
        config: MnekoConfig,
    ): GateReason? = if (sentence.codePointCount(0, sentence.length) <= 1) GateReason.SINGLE_CHAR else null
}

/** 软 DENY：超长句。 */
class TooLongRule : GateRule {
    override fun evaluate(
        context: MnekoContext,
        sentence: String,
        config: MnekoConfig,
    ): GateReason? =
        if (sentence.codePointCount(0, sentence.length) > config.maxSentenceChars) GateReason.TOO_LONG else null
}

/** 软 DENY：句尾已含追加词（含全半角变体）。 */
class AlreadyMeowRule(
    private val tracker: SentenceTracker,
) : GateRule {
    override fun evaluate(
        context: MnekoContext,
        sentence: String,
        config: MnekoConfig,
    ): GateReason? = if (tracker.endsWithMeow(sentence)) GateReason.ALREADY_MEOW else null
}

/** 软 DENY：命令/提及语义。 */
class CommandMentionRule : GateRule {
    private var cachedPattern: String? = null
    private var compiled: Pattern? = null

    override fun evaluate(
        context: MnekoContext,
        sentence: String,
        config: MnekoConfig,
    ): GateReason? {
        val trimmed = sentence.trimStart()
        if (trimmed.isNotEmpty() && config.gate.commandPrefixChars.indexOf(trimmed[0]) >= 0) {
            return GateReason.COMMAND_MENTION
        }
        val pattern = mentionPattern(config.gate.mentionPattern)
        return if (pattern.matcher(sentence).find()) GateReason.COMMAND_MENTION else null
    }

    private fun mentionPattern(source: String): Pattern {
        if (cachedPattern != source) {
            cachedPattern = source
            compiled = Pattern.compile(source)
        }
        return compiled!!
    }
}

/** 语言判定：汉字数不足。 */
class CjkCountRule : GateRule {
    override fun evaluate(
        context: MnekoContext,
        sentence: String,
        config: MnekoConfig,
    ): GateReason? = if (countHan(sentence) < config.minCjkChars) GateReason.TOO_FEW_CJK else null
}

/** 语言判定：汉字占比不足。 */
class CjkRatioRule : GateRule {
    override fun evaluate(
        context: MnekoContext,
        sentence: String,
        config: MnekoConfig,
    ): GateReason? {
        var total = 0
        var i = 0
        while (i < sentence.length) {
            val cp = sentence.codePointAt(i)
            if (!Character.isWhitespace(cp)) total++
            i += Character.charCount(cp)
        }
        if (total == 0) return GateReason.TOO_FEW_CJK
        val ratio = countHan(sentence).toDouble() / total
        return if (ratio < config.minCjkRatio) GateReason.LOW_CJK_RATIO else null
    }
}

internal fun countHan(text: String): Int {
    var count = 0
    var i = 0
    while (i < text.length) {
        val cp = text.codePointAt(i)
        if (Character.UnicodeScript.of(cp) == Character.UnicodeScript.HAN) count++
        i += Character.charCount(cp)
    }
    return count
}
