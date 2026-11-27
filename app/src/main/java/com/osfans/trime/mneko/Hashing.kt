/*
 * SPDX-FileCopyrightText: 2025 Mneko contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.osfans.trime.mneko

import java.util.zip.CRC32

object Hashing {
    /** 与 java.util.zip.CRC32 一致，对 UTF-8 字节序列计算。 */
    fun crc32(text: String): Long {
        val crc = CRC32()
        crc.update(text.toByteArray(Charsets.UTF_8))
        return crc.value
    }
}
