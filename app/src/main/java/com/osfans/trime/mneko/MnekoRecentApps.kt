/*
 * SPDX-FileCopyrightText: 2025 Mneko contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.osfans.trime.mneko

/**
 * 「最近输入过的目标应用」清单。
 *
 * 输入法在每次唤起时本来就能拿到目标应用的包名，所以这里不枚举已安装应用，
 * 也就不需要 QUERY_ALL_PACKAGES 之类的包可见性权限。设置页只把这份历史当作
 * 「不追加的应用」候选，用户勾选后写入覆盖层。
 *
 * 纯逻辑实现：不碰 SharedPreferences，存储由调用方负责，便于单元测试。
 */
object MnekoRecentApps {
    /**
     * 候选列表上限。纯界面用的历史长度，不参与闸门判定，也不影响追加行为，
     * 因此就地保留而不进配置。
     */
    const val MAX_ENTRIES: Int = 20

    private const val SEPARATOR = "\n"
    private const val MAX_PACKAGE_CHARS = 128
    private val PACKAGE_PATTERN = Regex("^[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)+$")

    /** 包名是否形如 `a.b.c`；空串、系统占位名与超长串一律忽略。 */
    fun isValidPackage(packageName: String): Boolean =
        packageName.length in 3..MAX_PACKAGE_CHARS && PACKAGE_PATTERN.matches(packageName)

    /**
     * 把刚出现过的包名放到队首：已存在则提前，未存在则插入，超过上限截断。
     *
     * @return 新列表；输入非法或与现状一致时原样返回同一对象，调用方可据此跳过写盘。
     */
    fun push(
        existing: List<String>,
        packageName: String,
        limit: Int = MAX_ENTRIES,
    ): List<String> {
        val pkg = packageName.trim()
        if (!isValidPackage(pkg)) return existing
        if (existing.firstOrNull() == pkg) return existing
        val next = ArrayList<String>(existing.size + 1)
        next.add(pkg)
        for (item in existing) {
            if (item != pkg && next.size < limit) next.add(item)
        }
        return next
    }

    fun encode(list: List<String>): String = list.joinToString(SEPARATOR)

    fun decode(raw: String?): List<String> =
        raw
            ?.split(SEPARATOR)
            ?.map { it.trim() }
            ?.filter { isValidPackage(it) }
            ?.distinct()
            .orEmpty()
}
