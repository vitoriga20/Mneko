/*
 * SPDX-FileCopyrightText: 2025 Mneko contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.osfans.trime.ui.main.mneko

import android.content.Context
import com.osfans.trime.mneko.MnekoConfig
import com.osfans.trime.mneko.MnekoConfigLoader

/**
 * 首页与喵语页的预览样例：直接取内置配置里的分隔符、喵字与精选颜文字，
 * 不额外维护演示文案，配置改动后预览自动跟随。
 */
object MnekoSamples {
    @Volatile
    private var cached: MnekoConfig? = null

    fun config(context: Context): MnekoConfig? {
        cached?.let { return it }
        val loaded =
            runCatching {
                context.assets.open(MnekoConfigLoader.DEFAULT_ASSET).use { MnekoConfigLoader.load(it) }
            }.getOrNull()
        cached = loaded
        return loaded
    }

    fun moods(context: Context): List<String> = config(context)?.kaomoji?.keys?.toList().orEmpty()

    fun sample(context: Context, base: String, mood: String): String {
        val cfg = config(context) ?: return base
        val kaomoji = cfg.kaomoji[mood]?.firstOrNull().orEmpty()
        val suffix =
            if (kaomoji.isEmpty()) {
                cfg.separator + cfg.meowToken
            } else {
                cfg.separator + cfg.meowToken + cfg.separator + kaomoji
            }
        return base + suffix
    }

    fun happyPreview(context: Context, base: String): String = sample(context, base, "happy")
}
