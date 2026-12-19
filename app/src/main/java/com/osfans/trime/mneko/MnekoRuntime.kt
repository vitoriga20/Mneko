/*
 * SPDX-FileCopyrightText: 2025 Mneko contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.osfans.trime.mneko

import android.inputmethodservice.InputMethodService
import android.os.Handler
import android.os.Looper
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import com.osfans.trime.mneko.emotion.EmotionModel
import com.osfans.trime.mneko.emotion.Mood
import java.util.concurrent.atomic.AtomicInteger
import timber.log.Timber

/**
 * Android 胶水层：配置异步加载、编辑器上下文构建、发送前校验。
 * 只持有 [InputMethodService] 以访问 InputConnection 等平台能力。
 */
class MnekoRuntime(
    private val service: InputMethodService,
    private val asciiModeProvider: () -> Boolean,
    private val assetsProvider: () -> android.content.res.AssetManager,
    private val textCommitter: (String) -> Unit = {},
    private val isComposingProvider: () -> Boolean = { false },
    /** 设置页写入的覆盖值；null 字段沿用 assets 配置。 */
    private val overridesProvider: () -> MnekoOverrides = { MnekoOverrides.EMPTY },
    /** 记录本次输入的目标应用，供设置页「不追加的应用」做候选；默认不关心。 */
    private val onPackageSeen: (String) -> Unit = {},
) {
    private val handler = Handler(Looper.getMainLooper())

    @Volatile
    private var config: MnekoConfig? = null

    @Volatile
    private var committer: MnekoCommitter? = null

    private val session = InputSession()
    private var connection: InputConnection? = null
    private var editorSuspended = false
    private var hasSelection = false
    private var voiceSnapshot: EditorSnapshot? = null

    /** 上一次上报过的目标包名：只在切换应用时写一次历史，避免每次唤起都落盘。 */
    private var lastSeenPackage: String = ""

    /** 配置重载的防抖任务：设置页拖动滑块会连续写值，只重载最后一次。 */
    private var reloadRunnable: Runnable? = null

    /** 材料库解析结果缓存：覆盖值只改阈值时不重复加载上万条材料。 */
    @Volatile
    private var kaomojiPools: Map<String, KaomojiPool>? = null

    /**
     * 缓存指纹：材料库开关 + 用户自定义/禁用内容。
     * 只比较开关会让"新增或禁用一条颜文字"在重启前不生效，因此必须带上覆盖层本身。
     */
    @Volatile
    private var kaomojiPoolsSignature: Pair<Boolean, MnekoKaomojiOverlay>? = null

    /** 配置代次：连续重载时只让最后一次生效，避免旧线程覆盖新配置。 */
    private val loadGeneration = AtomicInteger()

    fun start() {
        loadNow()
    }

    fun reload() {
        invalidate()
        loadGeneration.incrementAndGet()
        config = null
        committer = null
        reloadRunnable?.let { handler.removeCallbacks(it) }
        reloadRunnable = Runnable { loadNow() }.also { handler.postDelayed(it, RELOAD_DEBOUNCE_MS) }
    }

    fun close() {
        onEditorFinished()
        loadGeneration.incrementAndGet()
        reloadRunnable?.let { handler.removeCallbacks(it) }
    }

    private fun loadNow() {
        val generation = loadGeneration.incrementAndGet()
        Thread {
            runCatching {
                val loaded = assetsProvider().open(MnekoConfigLoader.DEFAULT_ASSET).use { MnekoConfigLoader.load(it) }
                    ?: return@Thread
                val overrides = overridesProvider()
                val effective = overrides.applyTo(loaded)
                if (generation != loadGeneration.get()) return@Thread
                val pools = resolvePools(effective, overrides.kaomojiOverlay)
                val model = runCatching { loadEmotionModel(effective) }.getOrNull()
                val ready = MnekoCommitter(effective.copy(enabled = true), model, pools)
                handler.post {
                    if (generation == loadGeneration.get()) {
                        config = effective
                        committer = ready
                    }
                }
            }.onFailure { Timber.w("Mneko configuration unavailable") }
        }.start()
    }

    /** 材料库开关与自定义内容都不变时复用已解析的池子；精选、自己的与材料库分层保留。 */
    @Synchronized
    private fun resolvePools(
        cfg: MnekoConfig,
        overlay: MnekoKaomojiOverlay,
    ): Map<String, KaomojiPool> {
        val signature = cfg.kaomojiLibrary.enabled to overlay
        kaomojiPools?.let { cached ->
            if (kaomojiPoolsSignature == signature) return cached
        }
        val fallback = KaomojiLibrary.curatedOnly(cfg.kaomoji, overlay.mine, overlay.hidden)
        val built =
            if (cfg.kaomojiLibrary.enabled) {
                try {
                    KaomojiLibrary.load(
                        readAsset = ::readAssetBytes,
                        indexAsset = cfg.kaomojiLibrary.indexAsset,
                        curated = cfg.kaomoji,
                        mine = overlay.mine,
                        hidden = overlay.hidden,
                    )
                } catch (t: Throwable) {
                    if (cfg.debugLog) Timber.w(t, "Mneko kaomoji library failed")
                    fallback
                }
            } else {
                fallback
            }
        kaomojiPools = built
        kaomojiPoolsSignature = signature
        return built
    }

    private fun readAssetBytes(path: String): ByteArray? =
        try {
            assetsProvider().open(path).use { it.readBytes() }
        } catch (_: Throwable) {
            null
        }

    /** 模型缺失、sha256 不符或解析失败时静默回退规则引擎。 */
    private fun loadEmotionModel(cfg: MnekoConfig): EmotionModel? {
        val modelConfig = cfg.emotion.model ?: return null
        if (!modelConfig.enabled) return null
        val bytes = readAssetBytes(modelConfig.asset) ?: return null
        if (EmotionModel.sha256(bytes) != modelConfig.sha256) return null
        return EmotionModel.load(bytes)
    }

    fun onEditorStarted(info: EditorInfo) {
        invalidate()
        hasSelection = false
        editorSuspended = false
        committer?.onEditorStarted()
        buildContext(info)
    }

    fun onInputViewStarted(info: EditorInfo) {
        invalidate()
        buildContext(info)
    }

    fun onEditorFinished() {
        invalidate()
        hasSelection = false
        committer?.onEditorFinished()
    }

    fun invalidate() {
        session.cancel()
        connection = null
        voiceSnapshot = null
    }

    fun onSelectionChanged(start: Int, end: Int) {
        hasSelection = start != end
        if (hasSelection) {
            invalidate()
            return
        }
        val expected = session.pending?.snapshot ?: voiceSnapshot ?: return
        if (start != expected.cursor) invalidate()
    }

    private fun editor(): AndroidCommitSink? {
        if (editorSuspended) return null
        val c = committer ?: return null
        val info = service.currentInputEditorInfo ?: return null
        val ctx = buildContext(info)
        if (!c.canRead(ctx)) return null
        c.onContextUpdated(ctx)
        return AndroidCommitSink(service.currentInputConnection ?: return null)
    }

    fun onTextCommitted(text: String, source: InputSource) {
        invalidate()
        if (config?.enabled != true || !source.eligible || text.isBlank()) return
        val cfg = config ?: return
        val sink = editor() ?: return
        val snapshot = sink.read(cfg.maxScanChars) ?: return
        if (!snapshot.before.endsWith(text) || snapshot.before.isBlank()) return
        connection = service.currentInputConnection
        committer?.onTextCommitted(text)
        session.armForSend(snapshot)
    }

    fun onSend() {
        val task = session.take() ?: return
        val current = connection
        invalidate()
        if (current == null || current !== service.currentInputConnection || safeComposing()) return
        runCatching {
            val sink = editor() ?: return
            val active = committer ?: return
            val outcome = active.confirm(MnekoTrigger.ENTER, sink, task.snapshot)
            debugLog("send decision: ${outcome.reason}")
            if (active.suspended) editorSuspended = true
        }.onFailure { debugLog("confirmation skipped") }
    }

    fun previewMood(): Mood? {
        if (hasSelection) return null
        val cfg = config?.takeIf { it.enabled } ?: return null
        val sink = editor() ?: return null
        val snapshot = runCatching { sink.read(cfg.maxScanChars) }.getOrNull() ?: return null
        return committer?.previewMood(snapshot.before)
    }

    fun setMoodOverride(mood: Mood?): Boolean {
        if (hasSelection) return false
        val cfg = config?.takeIf { it.enabled } ?: return false
        val sink = editor() ?: return false
        val snapshot = runCatching { sink.read(cfg.maxScanChars) }.getOrNull() ?: return false
        return committer?.setMoodOverride(snapshot.before, mood) == true
    }

    fun voiceConfig(): VoiceConfig? = config?.voice?.takeIf { it.enabled }

    fun beginVoiceInput(): Long? {
        invalidate()
        val cfg = config ?: return null
        if (!service.isInputViewShown || safeComposing()) return null
        voiceSnapshot = editor()?.read(cfg.maxScanChars) ?: return null
        connection = service.currentInputConnection
        return session.beginVoice()
    }

    fun onVoiceResult(token: Long, text: String?) {
        if (!session.acceptVoice(token)) return
        val snapshot = voiceSnapshot
        val current = connection
        invalidate()
        val cfg = config ?: return
        if (!cfg.voice.enabled || text.isNullOrBlank() || !service.isInputViewShown || safeComposing()) return
        if (snapshot == null || current !== service.currentInputConnection) return
        if (editor()?.read(cfg.maxScanChars) != snapshot) return
        val value = VoiceText.compact(text.trim()).take(cfg.voice.resultMaxChars)
        if (value.isNotBlank()) runCatching { textCommitter(value) }
    }

    private fun buildContext(info: EditorInfo): MnekoContext {
        val packageName = info.packageName.orEmpty()
        if (packageName.isNotEmpty() && packageName != lastSeenPackage) {
            lastSeenPackage = packageName
            try {
                onPackageSeen(packageName)
            } catch (t: Throwable) {
                debugLog("onPackageSeen failed", t)
            }
        }
        return MnekoContext(
            inputType = info.inputType,
            imeOptions = info.imeOptions,
            packageName = packageName,
            asciiMode = safeAsciiMode(),
        )
    }

    private fun safeAsciiMode(): Boolean =
        try {
            asciiModeProvider()
        } catch (_: Throwable) {
            true
        }

    private fun safeComposing(): Boolean =
        try {
            isComposingProvider()
        } catch (_: Throwable) {
            true
        }

    private fun debugLog(
        message: String,
        throwable: Throwable? = null,
    ) {
        if (config?.debugLog == true) Timber.d(throwable, message)
    }

    private companion object {
        const val RELOAD_DEBOUNCE_MS = 300L
    }
}
