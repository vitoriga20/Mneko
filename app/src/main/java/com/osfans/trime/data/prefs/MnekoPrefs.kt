/*
 * SPDX-FileCopyrightText: 2025 Mneko contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.osfans.trime.data.prefs

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.osfans.trime.R
import com.osfans.trime.mneko.MnekoConfigLoader
import com.osfans.trime.mneko.MnekoKaomojiCodec
import com.osfans.trime.mneko.MnekoKaomojiOverlay
import com.osfans.trime.mneko.MnekoOverrides
import com.osfans.trime.mneko.MnekoRecentApps
import com.osfans.trime.util.appContext
import kotlin.math.roundToInt

private const val PERCENT_SCALE = 100.0

/**
 * 设置页的出厂默认值：只从 assets 配置读取，代码里不再写第二份阈值。
 *
 * 配置缺失时喵语本身不可用，这里返回全零占位值，设置页仍可打开但不生效。
 */
data class MnekoPrefDefaults(
    val enabled: Boolean,
    val libraryEnabled: Boolean,
    val avoidRecent: Int,
    val curatedWeightPercent: Int,
    val mineWeightPercent: Int,
    val kaomojiMinConfidencePercent: Int,
    val neutralMaxConfidencePercent: Int,
    val allowInSearch: Boolean,
    /** 出厂黑名单：设置页的候选预填值，用户取消勾选后也会从覆盖层里去掉。 */
    val blockedPackages: List<String>,
)

object MnekoPrefDefaultsSource {
    @Volatile
    private var cached: MnekoPrefDefaults? = null

    fun get(context: Context = appContext): MnekoPrefDefaults {
        cached?.let { return it }
        synchronized(this) {
            cached?.let { return it }
            val config =
                try {
                    context.assets.open(MnekoConfigLoader.DEFAULT_ASSET).use { MnekoConfigLoader.load(it) }
                } catch (_: Throwable) {
                    null
                }
            val value =
                if (config == null) {
                    MnekoPrefDefaults(
                        enabled = false,
                        libraryEnabled = false,
                        avoidRecent = 0,
                        curatedWeightPercent = 0,
                        mineWeightPercent = 0,
                        kaomojiMinConfidencePercent = 0,
                        neutralMaxConfidencePercent = 0,
                        allowInSearch = false,
                        blockedPackages = emptyList(),
                    )
                } else {
                    MnekoPrefDefaults(
                        enabled = config.enabled,
                        libraryEnabled = config.kaomojiLibrary.enabled,
                        avoidRecent = config.kaomojiSelection.avoidRecent,
                        curatedWeightPercent = config.kaomojiSelection.curatedWeight.toPercent(),
                        mineWeightPercent = config.kaomojiSelection.mineWeight.toPercent(),
                        kaomojiMinConfidencePercent = config.emotion.kaomojiMinConfidence.toPercent(),
                        neutralMaxConfidencePercent = config.emotion.neutralMaxConfidence.toPercent(),
                        allowInSearch = config.allowInSearch,
                        blockedPackages = config.blockedPackages,
                    )
                }
            cached = value
            return value
        }
    }

    private fun Double.toPercent(): Int = (this * PERCENT_SCALE).roundToInt()
}

/**
 * 喵语设置项：存的是“用户覆盖值”，未写过的键沿用 assets 配置默认值。
 *
 * [overrides] 只把用户真正改过的键交给运行时，避免默认值在两侧各存一份。
 */
class Mneko(
    shared: SharedPreferences,
) : PreferenceDelegateOwner(shared, R.string.mneko) {
    private val defaults = MnekoPrefDefaultsSource.get()

    val enabled =
        switch(
            R.string.mneko_enabled,
            ENABLED,
            defaults.enabled,
            R.string.mneko_enabled_summary,
        )

    val libraryEnabled =
        switch(
            R.string.mneko_library_enabled,
            LIBRARY_ENABLED,
            defaults.libraryEnabled,
            R.string.mneko_library_enabled_summary,
        ) { enabled.getValue() }

    /** 搜索框里是否也追加；关掉后 IME_ACTION_SEARCH 的输入框一律跳过。 */
    val allowInSearch =
        switch(
            R.string.mneko_allow_in_search,
            ALLOW_IN_SEARCH,
            defaults.allowInSearch,
            R.string.mneko_allow_in_search_summary,
        ) { enabled.getValue() }

    val avoidRecent =
        int(
            R.string.mneko_avoid_recent,
            AVOID_RECENT,
            defaults.avoidRecent,
            0,
            AVOID_RECENT_MAX,
            appContext.getString(R.string.mneko_unit_items),
            1,
            enableUiOn = { enabled.getValue() },
        )

    val curatedWeight =
        int(
            R.string.mneko_curated_weight,
            CURATED_WEIGHT,
            defaults.curatedWeightPercent,
            0,
            PERCENT_MAX,
            PERCENT_UNIT,
            PERCENT_STEP,
            enableUiOn = { enabled.getValue() },
        )

    val mineWeight =
        int(
            R.string.mneko_mine_weight,
            MINE_WEIGHT,
            defaults.mineWeightPercent,
            0,
            PERCENT_MAX,
            PERCENT_UNIT,
            PERCENT_STEP,
            enableUiOn = { enabled.getValue() },
        )

    val kaomojiMinConfidence =
        int(
            R.string.mneko_kaomoji_min_confidence,
            KAOMOJI_MIN_CONFIDENCE,
            defaults.kaomojiMinConfidencePercent,
            0,
            PERCENT_MAX,
            PERCENT_UNIT,
            PERCENT_STEP,
            enableUiOn = { enabled.getValue() },
        )

    val neutralMaxConfidence =
        int(
            R.string.mneko_neutral_max_confidence,
            NEUTRAL_MAX_CONFIDENCE,
            defaults.neutralMaxConfidencePercent,
            0,
            PERCENT_MAX,
            PERCENT_UNIT,
            PERCENT_STEP,
            enableUiOn = { enabled.getValue() },
        )

    /** 运行时读取的覆盖值：只有被用户写过的键才非 null。 */
    fun overrides(): MnekoOverrides {
        val minConfidence = kaomojiMinConfidence.takeIfOverridden()?.toRatio()
        val neutralMax = neutralMaxConfidence.takeIfOverridden()?.toRatio()
        return MnekoOverrides(
            enabled = enabled.takeIfOverridden(),
            libraryEnabled = libraryEnabled.takeIfOverridden(),
            avoidRecent = avoidRecent.takeIfOverridden(),
            curatedWeight = curatedWeight.takeIfOverridden()?.toRatio(),
            mineWeight = mineWeight.takeIfOverridden()?.toRatio(),
            kaomojiMinConfidence = minConfidence,
            neutralMaxConfidence = neutralMax,
            allowInSearch = allowInSearch.takeIfOverridden(),
            // 空列表是合法的覆盖（表示不屏蔽任何应用），所以判 contains 而不是判空
            blockedPackages = if (sharedPreferences.contains(BLOCKED_PACKAGES)) blockedPackages() else null,
            kaomojiOverlay = kaomojiOverlay(),
        )
    }

    /** 不追加的应用：有覆盖用覆盖，否则回落到出厂黑名单。 */
    fun blockedPackages(): List<String> =
        sharedPreferences.getStringSet(BLOCKED_PACKAGES, null)?.sorted() ?: defaults.blockedPackages

    /** 写入完整黑名单；非法包名与重复项直接丢弃。 */
    fun setBlockedPackages(packages: List<String>) {
        val value =
            packages
                .map { it.trim() }
                .filter { MnekoRecentApps.isValidPackage(it) }
                .distinct()
                .toHashSet()
        // 与出厂值一致时不落覆盖，保证配置文件升级后仍能跟随新默认值
        if (value == defaults.blockedPackages.toSet()) {
            sharedPreferences.edit { remove(BLOCKED_PACKAGES) }
            return
        }
        sharedPreferences.edit { putStringSet(BLOCKED_PACKAGES, value) }
    }

    /**
     * 最近输入过的目标应用（最新在前）。
     *
     * 只记录输入法真正被唤起过的包名，不枚举已安装应用，因此不涉及包可见性权限。
     */
    fun recentApps(): List<String> = MnekoRecentApps.decode(sharedPreferences.getString(RECENT_APPS, null))

    /** 包名变化时才写盘，避免每次唤起键盘都触发一次磁盘写入。 */
    fun rememberRecentApp(packageName: String) {
        val current = recentApps()
        val next = MnekoRecentApps.push(current, packageName)
        if (next === current) return
        sharedPreferences.edit { putString(RECENT_APPS, MnekoRecentApps.encode(next)) }
    }

    /** 清空使用记录：只删这份历史，不影响已保存的黑名单。 */
    fun clearRecentApps() {
        sharedPreferences.edit { remove(RECENT_APPS) }
    }

    /** 用户自己添加与被禁用的内置条目；坏数据由编解码层回退为空覆盖。 */
    fun kaomojiOverlay(): MnekoKaomojiOverlay =
        MnekoKaomojiCodec.decode(sharedPreferences.getString(USER_KAOMOJI, null))

    /**
     * 写入覆盖层。自定义与禁用清单共用同一个键，写一次即触发一次运行时重载，
     * 避免“加完颜文字要重启输入法才生效”。
     */
    fun saveKaomojiOverlay(overlay: MnekoKaomojiOverlay) {
        sharedPreferences.edit { putString(USER_KAOMOJI, MnekoKaomojiCodec.encode(overlay)) }
    }

    /** 只清自定义与禁用，不影响阈值与开关设置。 */
    fun clearKaomojiOverlay() {
        sharedPreferences.edit { remove(USER_KAOMOJI) }
    }

    /** 丢弃全部覆盖值，回到 assets 配置默认值。 */
    fun reset() {
        sharedPreferences.edit {
            KEYS.forEach { remove(it) }
        }
    }

    /**
     * 清掉“只是回显默认值”的开关写入。
     *
     * androidx 的 SwitchPreference 在首次渲染时会把默认值持久化，导致没点过的开关键
     * 也被当成用户覆盖，后续配置升级无法跟随。渲染完发现与出厂值相同就移除。
     */
    fun dropPinnedDefaults() {
        if (sharedPreferences.getBoolean(ENABLED, defaults.enabled) == defaults.enabled) {
            sharedPreferences.edit { remove(ENABLED) }
        }
        if (sharedPreferences.getBoolean(LIBRARY_ENABLED, defaults.libraryEnabled) == defaults.libraryEnabled) {
            sharedPreferences.edit { remove(LIBRARY_ENABLED) }
        }
        if (sharedPreferences.getBoolean(ALLOW_IN_SEARCH, defaults.allowInSearch) == defaults.allowInSearch) {
            sharedPreferences.edit { remove(ALLOW_IN_SEARCH) }
        }
    }

    /** 是否属于喵语设置键，供服务端过滤偏好变更回调。 */
    fun isOwnKey(key: String?): Boolean = key != null && (key in KEYS || key == USER_KAOMOJI)

    private fun <T : Any> PreferenceDelegate<T>.takeIfOverridden(): T? = if (sharedPreferences.contains(key)) getValue() else null

    private fun Int.toRatio(): Double = this / PERCENT_SCALE

    companion object {
        /** 键盘开关用的状态名：只影响按键文案，不写入 Rime 运行时选项。 */
        const val TOGGLE_OPTION = "mneko_mode"

        const val ENABLED = "mneko__enabled"
        const val LIBRARY_ENABLED = "mneko__library_enabled"
        const val AVOID_RECENT = "mneko__avoid_recent"
        const val CURATED_WEIGHT = "mneko__curated_weight"
        const val MINE_WEIGHT = "mneko__mine_weight"
        const val KAOMOJI_MIN_CONFIDENCE = "mneko__kaomoji_min_confidence"
        const val NEUTRAL_MAX_CONFIDENCE = "mneko__neutral_max_confidence"
        const val ALLOW_IN_SEARCH = "mneko__allow_in_search"
        const val BLOCKED_PACKAGES = "mneko__blocked_packages"

        /**
         * 最近输入目标的存储键。
         *
         * 故意不放进 [KEYS]：它只是设置页的候选来源，改了不该触发运行时重载，
         * 「恢复默认」也不必清掉这份历史。
         */
        const val RECENT_APPS = "mneko__recent_apps"

        /**
         * 自定义与禁用覆盖层的存储键。
         *
         * 故意不放进 [KEYS]：「恢复默认」只回滚阈值与开关，用户手写的颜文字不应被一起清掉。
         */
        const val USER_KAOMOJI = "mneko__user_kaomoji"

        /** 去重窗口的 UI 上限：再大对观感没有收益，只会让层内重抽兜底更频繁。 */
        private const val AVOID_RECENT_MAX = 10

        /** 占比统一按百分数存储，设置页与运行时收敛共用同一个刻度。 */
        const val PERCENT_MAX = 100
        private const val PERCENT_STEP = 5
        private const val PERCENT_UNIT = "%"

        private val KEYS =
            setOf(
                ENABLED,
                LIBRARY_ENABLED,
                AVOID_RECENT,
                CURATED_WEIGHT,
                MINE_WEIGHT,
                KAOMOJI_MIN_CONFIDENCE,
                NEUTRAL_MAX_CONFIDENCE,
                ALLOW_IN_SEARCH,
                BLOCKED_PACKAGES,
            )
    }
}
