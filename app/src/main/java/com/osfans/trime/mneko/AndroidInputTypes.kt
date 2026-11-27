/*
 * SPDX-FileCopyrightText: 2025 Mneko contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.osfans.trime.mneko

/**
 * Android InputType / EditorInfo 常量的镜像，用于让闸门保持纯 JVM 可测。
 * 数值与 android.text.InputType / android.view.inputmethod.EditorInfo 保持一致，
 * 属于平台契约而非可调参数，因此不放进配置文件。
 */
internal object AndroidInputTypes {
    const val TYPE_MASK_CLASS: Int = 0x0000000f
    const val TYPE_MASK_VARIATION: Int = 0x00000ff0

    const val TYPE_CLASS_TEXT: Int = 0x00000001
    const val TYPE_CLASS_NUMBER: Int = 0x00000002
    const val TYPE_CLASS_PHONE: Int = 0x00000003

    const val TYPE_TEXT_FLAG_MULTI_LINE: Int = 0x00020000

    const val TYPE_TEXT_VARIATION_PASSWORD: Int = 0x00000080
    const val TYPE_TEXT_VARIATION_VISIBLE_PASSWORD: Int = 0x00000090
    const val TYPE_TEXT_VARIATION_EMAIL_ADDRESS: Int = 0x00000020
    const val TYPE_TEXT_VARIATION_URI: Int = 0x00000010
    const val TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS: Int = 0x000000d0
    const val TYPE_TEXT_VARIATION_WEB_PASSWORD: Int = 0x000000e0
    const val TYPE_NUMBER_VARIATION_PASSWORD: Int = 0x00000010
    const val TYPE_NUMBER_FLAG_DECIMAL: Int = 0x00002000

    const val IME_MASK_ACTION: Int = 0x000000ff
    const val IME_ACTION_SEARCH: Int = 0x00000003
}
