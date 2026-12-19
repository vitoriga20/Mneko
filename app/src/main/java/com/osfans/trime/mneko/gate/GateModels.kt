/*
 * SPDX-FileCopyrightText: 2025 Mneko contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.osfans.trime.mneko.gate

import com.osfans.trime.mneko.MnekoConfig
import com.osfans.trime.mneko.MnekoContext

/** 仅用于测试断言与 DEBUG 日志，不得携带原句内容。 */
enum class GateReason {
    ALLOWED,
    DISABLED,
    EMPTY_SENTENCE,
    PASSWORD,
    URI,
    EMAIL,
    NUMBER_ONLY,
    PHONE,
    BLOCKED_PACKAGE,
    ASCII_MODE,
    SEARCH,
    TOO_LONG,
    PASTE,
    ALREADY_MEOW,
    COMMAND_MENTION,
    TOO_FEW_CJK,
    LOW_CJK_RATIO,
    DUPLICATE,
    INJECT_FAILED,
    SUPPRESSED_CONTENT,
    NO_EMOTION,
    LOW_CONFIDENCE,
    NEEDS_CONFIRMATION,
    TIME_BUDGET,
    USER_SKIPPED,
}

data class GateResult(
    val allowed: Boolean,
    val reason: GateReason,
) {
    companion object {
        fun allow() = GateResult(true, GateReason.ALLOWED)

        fun deny(reason: GateReason) = GateResult(false, reason)
    }
}

/** 新增闸门规则时只实现本接口并注册，不改其它类。 */
fun interface GateRule {
    /** @return null 表示通过；非 null 表示拒绝原因。 */
    fun evaluate(
        context: MnekoContext,
        sentence: String,
        config: MnekoConfig,
    ): GateReason?
}
