/*
 * SPDX-FileCopyrightText: 2025 Mneko contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.osfans.trime.ui.main.mneko

import com.osfans.trime.core.RimeApi
import com.osfans.trime.core.SchemaItem

/**
 * librime 返回的“已启用方案”只有 id、没有显示名，直接取 name 会得到空串。
 * 这里用可部署方案列表补齐显示名，界面上的当前方案名才不会退化成空状态。
 */
suspend fun RimeApi.enabledSchemes(): List<SchemaItem> {
    val enabled = enabledSchemata().toList()
    if (enabled.isEmpty()) return emptyList()
    val available = availableSchemata().toList()
    return enabled.map { item ->
        if (item.name.isNotBlank()) {
            item
        } else {
            available.firstOrNull { it.id == item.id } ?: item
        }
    }
}
