/*
 * SPDX-FileCopyrightText: 2025 Mneko contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.osfans.trime.mneko

import com.osfans.trime.mneko.emotion.Mood
import kotlin.random.Random

/**
 * 分层随机选取：按「我的 → 精选 → 材料库」三段权重掷一次骰子决定层，再在层内均匀抽一条，
 * 并排除该情绪最近抽过的 `avoid_recent` 条，避免连续重样。
 *
 * 先按 12 类细情绪取池；细分类池为空时回退到粗情绪（例如 love/shy/fear/pain 没有材料时
 * 仍能用 cute/sad 的池）。neutral 只用手挑的中性精选，精选也为空时返回 null。
 *
 * 随机源可注入，单元测试用固定种子保证可复现；生产用 [Random.Default]。
 * 最近抽取记录只在进程内存中保留，不落盘，符合无持久化状态的约束。
 */
class KaomojiSelector(
    private val pools: Map<String, KaomojiPool>,
    private val selection: KaomojiSelectionConfig,
    private val random: Random = Random.Default,
) {
    /** 情绪 → 最近抽中的条目（队首最旧）。 */
    private val recent = HashMap<String, ArrayDeque<String>>()

    fun select(mood: Mood): String? {
        val key = resolvePoolKey(mood) ?: return null
        val pool = pools[key] ?: return null
        val tier = chooseTier(pool) ?: return null
        val chosen = pick(tier, key) ?: return null
        remember(key, chosen)
        return chosen
    }

    private fun resolvePoolKey(mood: Mood): String? {
        val own = pools[mood.configName]
        if (own != null && !own.isEmpty) return mood.configName
        if (mood.isNeutral) return null
        val parent = pools[mood.parent.configName]
        return if (parent != null && !parent.isEmpty) mood.parent.configName else null
    }

    /**
     * 一次骰子切三段：[0, mine_weight) 走「我的」，[mine_weight, mine_weight+curated_weight)
     * 走精选，其余走材料库。某层为空时跳过该区间而不是把概率重分配给其他层，
     * 保证用户调低材料库占比时不会凭空改变自己那层的命中率。
     */
    private fun chooseTier(pool: KaomojiPool): List<String>? {
        val mine = pool.mine
        val curated = pool.curated
        val library = pool.library
        if (mine.isEmpty() && curated.isEmpty() && library.isEmpty()) return null
        val roll = random.nextDouble()
        val curatedEdge = selection.mineWeight + selection.curatedWeight
        if (mine.isNotEmpty() && roll < selection.mineWeight) return mine
        if (curated.isNotEmpty() && roll < curatedEdge) return curated
        if (library.isNotEmpty()) return library
        // 材料库为空时，落在材料库区间的抽样回落到其他已有层
        return when {
            curated.isNotEmpty() -> curated
            mine.isNotEmpty() -> mine
            else -> null
        }
    }

    private fun pick(
        tier: List<String>,
        key: String,
    ): String? {
        if (tier.isEmpty()) return null
        val excluded = recent[key]?.toSet().orEmpty()
        val candidates = if (excluded.isEmpty()) tier else tier.filterNot { it in excluded }
        // 层内条目少于去重窗口时，排除后可能为空，此时允许整层重抽
        val pool = candidates.ifEmpty { tier }
        return pool[random.nextInt(pool.size)]
    }

    private fun remember(
        key: String,
        value: String,
    ) {
        val limit = selection.avoidRecent
        if (limit <= 0) return
        val queue = recent.getOrPut(key) { ArrayDeque() }
        queue.remove(value)
        queue.addLast(value)
        while (queue.size > limit) queue.removeFirst()
    }
}
