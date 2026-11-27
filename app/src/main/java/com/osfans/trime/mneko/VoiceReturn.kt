/*
 * SPDX-FileCopyrightText: 2025 Mneko contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.osfans.trime.mneko

/**
 * 判定“键盘重新出现时，光标前文本是否由外部（语音输入法等）新写入的整句”。
 *
 * 纯函数，便于单测；运行时只负责在输入视图重新出现时做一次比较。
 * 判定条件全部满足才返回 true：
 * 1. 上次键盘隐藏时读到过文本（[lastSeen] 非 null）；
 * 2. 当前文本以 [lastSeen] 为前缀（只在尾部新增，未改动旧内容）；
 * 3. 当前文本严格变长；
 * 4. 当前文本以句末标点收尾（外部语音识别结果通常自带句号）。
 */
object VoiceReturn {
    fun shouldAppend(
        lastSeen: String?,
        current: String?,
        terminalChars: String,
    ): Boolean {
        if (lastSeen == null || current == null) return false
        if (current.length <= lastSeen.length) return false
        if (!current.startsWith(lastSeen)) return false
        val last = current.lastOrNull() ?: return false
        return terminalChars.indexOf(last) >= 0
    }
}
