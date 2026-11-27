/*
 * SPDX-FileCopyrightText: 2025 Mneko contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.osfans.trime.mneko.gate

import com.osfans.trime.mneko.MnekoConfig
import com.osfans.trime.mneko.MnekoContext
import com.osfans.trime.mneko.SentenceTracker

/**
 * 三级短路闸门：硬 DENY → 软 DENY → 语言判定。
 * 规则顺序即注册顺序，任一 DENY 立即返回。
 */
class ContextGate(
    private val rules: List<GateRule>,
) {
    fun shouldApply(
        context: MnekoContext,
        sentence: String,
        config: MnekoConfig,
    ): GateResult {
        if (!config.enabled) return GateResult.deny(GateReason.DISABLED)
        if (sentence.isBlank()) return GateResult.deny(GateReason.EMPTY_SENTENCE)
        for (rule in rules) {
            val reason = rule.evaluate(context, sentence, config)
            if (reason != null) return GateResult.deny(reason)
        }
        return GateResult.allow()
    }

    companion object {
        fun createDefault(tracker: SentenceTracker): ContextGate =
            ContextGate(
                listOf(
                    // 硬 DENY
                    SecurityVariantRule(),
                    BlockedPackageRule(),
                    AsciiModeRule(),
                    // 软 DENY
                    SearchActionRule(),
                    SingleCharRule(),
                    TooLongRule(),
                    AlreadyMeowRule(tracker),
                    CommandMentionRule(),
                    // 语言判定
                    CjkCountRule(),
                    CjkRatioRule(),
                ),
            )
    }
}
