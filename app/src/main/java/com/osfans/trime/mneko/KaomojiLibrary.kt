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
 * 单个情绪的颜文字池：精选、自己的、材料库三层保留。
 *
 * 分层是为了让 [KaomojiSelector] 按各自权重决定抽哪一层：
 * 若合并成一个扁平列表，手挑的几条会被上万条材料库稀释到几乎抽不中。
 */
data class KaomojiPool(
    val curated: List<String> = emptyList(),
    /** 用户在应用内自己添加的条目，独立成层以便单独控制抽取概率。 */
    val mine: List<String> = emptyList(),
    val library: List<String> = emptyList(),
) {
    /** 精选在前、自己的居中、材料库在后。 */
    val all: List<String> get() = curated + mine + library

    val size: Int get() = curated.size + mine.size + library.size

    val isEmpty: Boolean get() = curated.isEmpty() && mine.isEmpty() && library.isEmpty()
}

/** 分类清单里的一个情绪分类，供设置页展示中文名与材料库规模。 */
data class KaomojiCategory(
    val mood: Mood,
    /** 材料库自带的中文名，清单缺失时回退到 [Mood.configName]。 */
    val nameZh: String,
    /** 清单申报的条数，仅用于概览；实际可用条数以解析后的池子为准。 */
    val declaredCount: Int,
)

/**
 * 内置颜文字材料库：读取 assets 下的分类清单与分文件条目，
 * 按材料库自身的 12 个细分类归并，与配置内精选分层合并。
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
     * @param curated 配置内精选条目，单独成层
     * @param mine 用户自己添加的条目，单独成层
     * @param hidden 被用户禁用的内置条目，精选与材料库在此统一过滤
     */
    fun load(
        readAsset: (String) -> ByteArray?,
        indexAsset: String,
        curated: Map<String, List<String>>,
        mine: Map<String, List<String>> = emptyMap(),
        hidden: Set<String> = emptySet(),
        maxCodePoints: Int = KaomojiRules.MAX_CODE_POINTS,
    ): Map<String, KaomojiPool> {
        val curatedByMood = LinkedHashMap<String, List<String>>()
        val mineByMood = LinkedHashMap<String, List<String>>()
        val libraryByMood = LinkedHashMap<String, MutableList<String>>()
        val seen = HashSet<String>()
        for (mood in Mood.kaomojiOrder) {
            val curatedItems = curated[mood.configName].orEmpty().filterNot { it in hidden }
            val mineItems = mine[mood.configName].orEmpty().filterNot { it in hidden }
            curatedByMood[mood.configName] = curatedItems
            mineByMood[mood.configName] = mineItems
            libraryByMood[mood.configName] = mutableListOf()
            seen.addAll(curatedItems)
            seen.addAll(mineItems)
        }

        val indexBytes = readAsset(indexAsset)
        if (indexBytes != null) {
            val index =
                try {
                    json.decodeFromString(LibraryIndex.serializer(), indexBytes.toString(Charsets.UTF_8))
                } catch (_: Throwable) {
                    null
                }
            if (index != null) {
                collectLibrary(index, indexAsset, readAsset, libraryByMood, seen, hidden, maxCodePoints)
            }
        }
        return snapshot(curatedByMood, mineByMood, libraryByMood)
    }

    /** 材料库关闭或加载失败时，只保留配置精选与自己的条目。 */
    fun curatedOnly(
        curated: Map<String, List<String>>,
        mine: Map<String, List<String>> = emptyMap(),
        hidden: Set<String> = emptySet(),
    ): Map<String, KaomojiPool> = Mood.kaomojiOrder.associate { mood ->
        mood.configName to
            KaomojiPool(
                curated = curated[mood.configName].orEmpty().filterNot { it in hidden },
                mine = mine[mood.configName].orEmpty().filterNot { it in hidden },
            )
    }

    /**
     * 只解析分类清单，不读分类文件，供设置页展示 12 类概览。
     *
     * 清单缺失或损坏时按 [Mood.kaomojiOrder] 返回空条目的分类，保证界面始终有 12 项。
     */
    fun loadCatalog(
        readAsset: (String) -> ByteArray?,
        indexAsset: String,
    ): List<KaomojiCategory> {
        val found = LinkedHashMap<Mood, KaomojiCategory>()
        val indexBytes = readAsset(indexAsset)
        if (indexBytes != null) {
            val index =
                try {
                    json.decodeFromString(LibraryIndex.serializer(), indexBytes.toString(Charsets.UTF_8))
                } catch (_: Throwable) {
                    null
                }
            index?.taxonomy?.forEach { category ->
                val mood = resolveMood(category) ?: return@forEach
                found[mood] =
                    KaomojiCategory(
                        mood = mood,
                        nameZh = category.nameZh.ifBlank { mood.configName },
                        declaredCount = category.count,
                    )
            }
        }
        return Mood.kaomojiOrder.map { mood ->
            found[mood] ?: KaomojiCategory(mood, mood.configName, 0)
        }
    }

    private fun collectLibrary(
        index: LibraryIndex,
        indexAsset: String,
        readAsset: (String) -> ByteArray?,
        libraryByMood: MutableMap<String, MutableList<String>>,
        seen: MutableSet<String>,
        hidden: Set<String>,
        maxCodePoints: Int,
    ) {
        // 分类文件路径相对 index.json 所在目录
        val baseDir = indexAsset.substringBeforeLast('/', "")
        for (category in index.taxonomy) {
            val mood = resolveMood(category) ?: continue
            // neutral 不出颜文字（提示词 §5），材料库对应分类直接跳过
            if (mood.isNeutral) continue
            val target = libraryByMood[mood.configName] ?: continue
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
                if (item in hidden) continue
                if (!seen.add(item)) continue
                target.add(item)
            }
        }
    }

    /** 优先使用材料库细分类 `id`，旧清单只有 `app_emotion` 时按其粗类归并。 */
    private fun resolveMood(category: LibraryCategory): Mood? = Mood.fromConfig(category.id)
        ?: Mood.fromConfig(category.appEmotion)

    private fun snapshot(
        curated: Map<String, List<String>>,
        mine: Map<String, List<String>>,
        library: Map<String, MutableList<String>>,
    ): Map<String, KaomojiPool> = Mood.kaomojiOrder.associate { mood ->
        val name = mood.configName
        name to
            KaomojiPool(
                curated = curated[name].orEmpty(),
                mine = mine[name].orEmpty(),
                library = library[name].orEmpty().toList(),
            )
    }

    @Serializable
    private data class LibraryIndex(
        val schema: Int = 0,
        val taxonomy: List<LibraryCategory> = emptyList(),
    )

    @Serializable
    private data class LibraryCategory(
        val id: String = "",
        @SerialName("app_emotion") val appEmotion: String = "",
        @SerialName("name_zh") val nameZh: String = "",
        val count: Int = 0,
        val file: String = "",
    )
}
