/*
 * SPDX-FileCopyrightText: 2025 Mneko contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.osfans.trime.mneko

/**
 * 设置页覆盖值：只承载用户在应用内改过的项，null 表示沿用 assets 配置。
 *
 * [applyTo] 负责把覆盖值并回配置并做范围收敛，保证合并结果一定能通过校验，
 * 不会因为用户把两个阈值调反了就整份配置作废、颜文字功能静默消失。
 *
 * [kaomojiOverlay] 不属于配置本身，只随覆盖值一起传给运行时；它由单独的
 * [com.osfans.trime.data.prefs.MnekoKaomojiStore] 持久化。
 */
data class MnekoOverrides(
    val enabled: Boolean? = null,
    val libraryEnabled: Boolean? = null,
    val avoidRecent: Int? = null,
    val curatedWeight: Double? = null,
    val mineWeight: Double? = null,
    val kaomojiMinConfidence: Double? = null,
    val neutralMaxConfidence: Double? = null,
    /** 搜索框里是否也追加；null 沿用出厂值。 */
    val allowInSearch: Boolean? = null,
    /**
     * 不追加的应用包名；null 沿用出厂黑名单。
     *
     * 语义是「完整列表」而不是追加：设置页会把出厂项预填进候选，用户取消勾选即真的解除，
     * 不会出现「改了配置却甩不掉出厂那几条」的情况。
     */
    val blockedPackages: List<String>? = null,
    val kaomojiOverlay: MnekoKaomojiOverlay = MnekoKaomojiOverlay.EMPTY,
) {
    fun applyTo(config: MnekoConfig): MnekoConfig {
        val minConfidence = (kaomojiMinConfidence ?: config.emotion.kaomojiMinConfidence).coerceIn(0.0, 1.0)
        // 校验要求 neutral_max_confidence <= kaomoji_min_confidence，这里直接收敛而不是报错
        val neutralMax = (neutralMaxConfidence ?: config.emotion.neutralMaxConfidence)
            .coerceIn(0.0, minConfidence)
        // 精选优先占位，剩余概率才分给「我的」，保证两者之和不会越过 1
        val curated = (curatedWeight ?: config.kaomojiSelection.curatedWeight).coerceIn(0.0, 1.0)
        val mine = (mineWeight ?: config.kaomojiSelection.mineWeight).coerceIn(0.0, 1.0 - curated)
        return config.copy(
            enabled = enabled ?: config.enabled,
            allowInSearch = allowInSearch ?: config.allowInSearch,
            blockedPackages = sanitizePackages(blockedPackages) ?: config.blockedPackages,
            kaomojiLibrary = config.kaomojiLibrary.copy(enabled = libraryEnabled ?: config.kaomojiLibrary.enabled),
            kaomojiSelection = config.kaomojiSelection.copy(
                avoidRecent = (avoidRecent ?: config.kaomojiSelection.avoidRecent).coerceAtLeast(0),
                curatedWeight = curated,
                mineWeight = mine,
            ),
            emotion = config.emotion.copy(
                kaomojiMinConfidence = minConfidence,
                neutralMaxConfidence = neutralMax,
            ),
        )
    }

    /** 覆盖层来自偏好存储，可能被外部写坏：丢弃非法包名、去重并限制数量。 */
    private fun sanitizePackages(source: List<String>?): List<String>? {
        if (source == null) return null
        // 空列表是用户主动「一个都不屏蔽」，要保留；被写坏的非空列表则回落到出厂值
        if (source.isEmpty()) return emptyList()
        val cleaned =
            source
                .map { it.trim() }
                .filter { MnekoRecentApps.isValidPackage(it) }
                .distinct()
                .take(MAX_BLOCKED_PACKAGES)
        return if (cleaned.isEmpty()) null else cleaned
    }

    companion object {
        /** 没有任何用户覆盖时的空值。 */
        val EMPTY: MnekoOverrides = MnekoOverrides()

        /** 防御性上限：界面最多只能勾到最近应用的历史条数，这里再兜一层。 */
        private const val MAX_BLOCKED_PACKAGES = 50
    }
}
