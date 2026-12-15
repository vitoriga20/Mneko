/*
 * SPDX-FileCopyrightText: 2025 Mneko contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.osfans.trime.ui.main.settings.mneko

import android.content.Context
import com.osfans.trime.mneko.KaomojiCategory
import com.osfans.trime.mneko.KaomojiEditLimits
import com.osfans.trime.mneko.KaomojiLibrary
import com.osfans.trime.mneko.KaomojiPool
import com.osfans.trime.mneko.MnekoConfig
import com.osfans.trime.mneko.MnekoConfigLoader
import com.osfans.trime.mneko.MnekoKaomojiOverlay
import com.osfans.trime.mneko.emotion.EmotionModel
import com.osfans.trime.mneko.emotion.Mood

/**
 * 颜文字库界面的数据来源：一次性解析材料库并缓存，避免每次进入分类都重读两万条。
 *
 * 材料库是否启用只影响输入时的抽取，不影响这里展示；用户改了自定义或禁用后，
 * 传入的覆盖层与缓存不一致时只重建池子，分类清单与模型能力保持不变。
 */
object MnekoKaomojiRepository {
    data class Snapshot(
        val catalog: List<KaomojiCategory>,
        val pools: Map<String, KaomojiPool>,
        val curated: Map<String, List<String>>,
        val limits: KaomojiEditLimits,
        /** 情绪模型实际支持的细类；为空表示模型未加载或校验失败。 */
        val modelLabels: Set<Mood>,
    )

    private class Base(
        val config: MnekoConfig?,
        val catalog: List<KaomojiCategory>,
        val limits: KaomojiEditLimits,
        val modelLabels: Set<Mood>,
    )

    @Volatile
    private var base: Base? = null

    @Volatile
    private var pools: Map<String, KaomojiPool>? = null

    @Volatile
    private var pooledOverlay: MnekoKaomojiOverlay? = null

    fun invalidate() {
        synchronized(this) {
            base = null
            pools = null
            pooledOverlay = null
        }
    }

    /** 必须在后台线程调用：首次会读取并解析整个材料库。 */
    fun snapshot(
        context: Context,
        overlay: MnekoKaomojiOverlay,
    ): Snapshot {
        synchronized(this) {
            val loadedBase = base ?: loadBase(context).also { base = it }
            val resolvedPools =
                if (pools != null && pooledOverlay == overlay) {
                    pools.orEmpty()
                } else {
                    buildPools(context, loadedBase.config, overlay).also {
                        pools = it
                        pooledOverlay = overlay
                    }
                }
            return Snapshot(
                catalog = loadedBase.catalog,
                pools = resolvedPools,
                curated = loadedBase.config?.kaomoji.orEmpty(),
                limits = loadedBase.limits,
                modelLabels = loadedBase.modelLabels,
            )
        }
    }

    private fun loadBase(context: Context): Base {
        val config = loadConfig(context)
        val readAsset = { path: String -> readAssetBytes(context, path) }
        val catalog = KaomojiLibrary.loadCatalog(readAsset, config?.kaomojiLibrary?.indexAsset.orEmpty())
        return Base(
            config = config,
            catalog = catalog,
            limits =
                config?.let {
                    KaomojiEditLimits(it.kaomojiUser.maxPerMood, it.kaomojiUser.maxTotal, it.kaomojiUser.maxHidden)
                } ?: KaomojiEditLimits(0, 0, 0),
            modelLabels = loadModelLabels(config, readAsset),
        )
    }

    private fun buildPools(
        context: Context,
        config: MnekoConfig?,
        overlay: MnekoKaomojiOverlay,
    ): Map<String, KaomojiPool> {
        if (config == null) return KaomojiLibrary.curatedOnly(emptyMap())
        val readAsset = { path: String -> readAssetBytes(context, path) }
        return try {
            KaomojiLibrary.load(
                readAsset = readAsset,
                indexAsset = config.kaomojiLibrary.indexAsset,
                curated = config.kaomoji,
                mine = overlay.mine,
                hidden = overlay.hidden,
            )
        } catch (_: Throwable) {
            KaomojiLibrary.curatedOnly(config.kaomoji, overlay.mine, overlay.hidden)
        }
    }

    private fun loadConfig(context: Context): MnekoConfig? =
        try {
            context.assets.open(MnekoConfigLoader.DEFAULT_ASSET).use { MnekoConfigLoader.load(it) }
        } catch (_: Throwable) {
            null
        }

    private fun loadModelLabels(
        config: MnekoConfig?,
        readAsset: (String) -> ByteArray?,
    ): Set<Mood> {
        val modelConfig = config?.emotion?.model?.takeIf { it.enabled } ?: return emptySet()
        val bytes = readAsset(modelConfig.asset) ?: return emptySet()
        if (EmotionModel.sha256(bytes) != modelConfig.sha256) return emptySet()
        return EmotionModel.load(bytes)?.labels?.toSet() ?: emptySet()
    }

    private fun readAssetBytes(
        context: Context,
        path: String,
    ): ByteArray? =
        try {
            context.assets.open(path).use { it.readBytes() }
        } catch (_: Throwable) {
            null
        }
}
