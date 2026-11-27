/*
 * SPDX-FileCopyrightText: 2025 Mneko contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.osfans.trime.mneko

import com.osfans.trime.mneko.emotion.Mood
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/**
 * 内置颜文字材料库：读取 assets 下的分类清单与分文件条目，
 * 按材料库自身的 12 个细分类归并，与配置内精选合并（精选始终排在最前）。
 *
 * 细分类缺失时由 [KaomojiSelector] 回退到粗情绪；本类只负责原样保留细分类。
 * 纯逻辑实现，资源由调用方注入读取函数，便于单元测试。
 */
object KaomojiLibrary {
    private val json =
        Json {
            ignoreUnknownKeys = true
            isLenient = false
        }

    private val stringList = ListSerializer(String.serializer())

    /**
     * @param readAsset 按 assets 相对路径读取字节，读不到返回 null
     * @param indexAsset 分类清单路径（来自配置）
     * @param curated 配置内精选条目，合并后排在各情绪最前
     */
    fun load(
        readAsset: (String) -> ByteArray?,
        indexAsset: String,
        curated: Map<String, List<String>>,
        maxCodePoints: Int = KaomojiRules.MAX_CODE_POINTS,
    ): Map<String, List<String>> {
        val merged = LinkedHashMap<String, MutableList<String>>()
        val seen = HashSet<String>()
        for (mood in Mood.kaomojiOrder) {
            val variants = (curated[mood.configName] ?: emptyList()).toMutableList()
            merged[mood.configName] = variants
            seen.addAll(variants)
        }

        val indexBytes = readAsset(indexAsset) ?: return snapshot(merged)
        val index =
            try {
                json.decodeFromString(LibraryIndex.serializer(), indexBytes.toString(Charsets.UTF_8))
            } catch (_: Throwable) {
                return snapshot(merged)
            }
        // 分类文件路径相对 index.json 所在目录
        val baseDir = indexAsset.substringBeforeLast('/', "")

        for (category in index.taxonomy) {
            val mood = resolveMood(category) ?: continue
            // neutral 不出颜文字（提示词 §5），材料库对应分类直接跳过
            if (mood.isNeutral) continue
            val target = merged[mood.configName] ?: continue
            val assetPath = if (baseDir.isEmpty()) category.file else "$baseDir/${category.file}"
            val bytes = readAsset(assetPath) ?: continue
            val items =
                try {
                    json.decodeFromString(stringList, bytes.toString(Charsets.UTF_8))
                } catch (_: Throwable) {
                    continue
                }
            for (item in items) {
                if (!KaomojiRules.isUsable(item, maxCodePoints)) continue
                if (!seen.add(item)) continue
                target.add(item)
            }
        }
        return snapshot(merged)
    }

    /** 优先使用材料库细分类 `id`，旧清单只有 `app_emotion` 时按其粗类归并。 */
    private fun resolveMood(category: LibraryCategory): Mood? =
        Mood.fromConfig(category.id)
            ?: Mood.fromConfig(category.appEmotion)

    private fun snapshot(source: Map<String, MutableList<String>>): Map<String, List<String>> =
        source.mapValues { (_, variants) -> variants.toList() }

    @Serializable
    private data class LibraryIndex(
        val schema: Int = 0,
        val taxonomy: List<LibraryCategory> = emptyList(),
    )

    @Serializable
    private data class LibraryCategory(
        val id: String = "",
        @SerialName("app_emotion") val appEmotion: String = "",
        val file: String = "",
    )
}
