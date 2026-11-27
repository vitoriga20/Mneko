/*
 * SPDX-FileCopyrightText: 2025 Mneko contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.osfans.trime.mneko

/**
 * 纯值对象。ContextGate 不得直接依赖 android.view.inputmethod.EditorInfo/InputType，
 * 因此 [inputType] 与 [imeOptions] 以原始 int 传入，并在 [AndroidInputTypes] 中镜像常量。
 */
data class MnekoContext(
    val inputType: Int,
    val imeOptions: Int,
    val packageName: String,
    val asciiMode: Boolean,
    val fieldInstanceId: Long,
)
