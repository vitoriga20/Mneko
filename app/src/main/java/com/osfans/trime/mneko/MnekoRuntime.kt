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
import timber.log.Timber

/**
 * Android 胶水层：配置异步加载、编辑器上下文构建、句末标点兜底计时。
 * 只持有 [InputMethodService] 以访问 InputConnection 等平台能力。
 */
class MnekoRuntime(
    private val service: InputMethodService,
    private val asciiModeProvider: () -> Boolean,
    private val assetsProvider: () -> android.content.res.AssetManager,
    private val textCommitter: (String) -> Unit = {},
    private val isComposingProvider: () -> Boolean = { false },
) {
    private val handler = Handler(Looper.getMainLooper())

    @Volatile
    private var config: MnekoConfig? = null

    @Volatile
    private var committer: MnekoCommitter? = null

    private var fieldCounter = 0L
    private var currentFieldId = -1L
    private var fallbackRunnable: Runnable? = null
    private var idleRunnable: Runnable? = null
    private var voiceReturnRunnable: Runnable? = null

    /** 本轮输入会话内是否由本输入法提交过文字；用于区分“用户刚输入过”和“旧文本原样收起键盘”。 */
    private var hasCommitSinceFieldStart = false

    /** 键盘收起时读到的光标前文本，用于判断语音输入法是否在本输入法不活跃期间写入了新句。 */
    private var lastHiddenText: String? = null
    private var lastHiddenPackage: String = ""

    /** 语音识别界面打开期间收起键盘，不应触发追加，等识别结果回来再统一处理。 */
    private var voicePending = false

    fun start() {
        Thread {
            val loaded =
                try {
                    assetsProvider().open(CONFIG_ASSET).use { MnekoConfigLoader.load(it) }
                } catch (_: Throwable) {
                    null
                }
            if (loaded != null && loaded.enabled) {
                // 先把配置内精选与内置材料库合并，再交给提交流程，避免运行期再判断来源。
                // 材料库任何异常都只回退到精选，不能连固定后缀一起失效。
                val ready =
                    if (loaded.kaomojiLibrary.enabled) {
                        val merged =
                            try {
                                KaomojiLibrary.load(
                                    readAsset = ::readAssetBytes,
                                    indexAsset = loaded.kaomojiLibrary.indexAsset,
                                    curated = loaded.kaomoji,
                                )
                            } catch (t: Throwable) {
                                if (loaded.debugLog) Timber.w(t, "Mneko kaomoji library failed")
                                loaded.kaomoji
                            }
                        loaded.copy(kaomoji = merged)
                    } else {
                        loaded
                    }
                config = ready
                val emotionModel = loadEmotionModel(ready)
                if (ready.debugLog && ready.emotion.model?.enabled == true && emotionModel == null) {
                    Timber.w("Mneko emotion model unavailable, falling back to rules")
                }
                committer = MnekoCommitter(ready, emotionModel)
                if (ready.debugLog) {
                    Timber.d("Mneko config loaded, kaomoji=${ready.kaomoji.values.sumOf { it.size }}")
                }
            } else if (loaded != null) {
                if (loaded.debugLog) Timber.d("Mneko disabled by config")
            }
        }.start()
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
        fieldCounter++
        currentFieldId = fieldCounter
        cancelFallback()
        cancelIdle()
        cancelVoiceReturn()
        hasCommitSinceFieldStart = false
        val ctx = buildContext(info)
        committer?.let {
            it.onEditorStarted(currentFieldId)
            it.onContextUpdated(ctx)
        }
    }

    fun onInputViewStarted(info: EditorInfo) {
        committer?.onContextUpdated(buildContext(info))
        scheduleVoiceReturnAppend(info)
    }

    fun onTextCommitted(text: String) {
        hasCommitSinceFieldStart = true
        val c = committer ?: return
        try {
            c.onTextCommitted(text)
            val cfg = config ?: return
            if (!cfg.enabled) return
            if (endsWithTerminal(text, cfg)) {
                scheduleFallback(cfg)
            } else {
                scheduleIdleFallback(cfg)
            }
        } catch (t: Throwable) {
            debugLog("onTextCommitted failed", t)
        }
    }

    fun onConfirmEnter() {
        cancelFallback()
        cancelIdle()
        confirm(MnekoTrigger.ENTER)
    }

    fun onFinishInput(finishingInput: Boolean) {
        cancelFallback()
        cancelIdle()
        cancelVoiceReturn()
        val ic = service.currentInputConnection ?: return
        if (voicePending) {
            rememberHiddenTail(ic)
            return
        }
        // 收起键盘（finishingInput=false）时，只有本轮确实输入过内容才追加；
        // 单纯重新唤起键盘又收起旧文本不应触发。
        if (!finishingInput && !hasCommitSinceFieldStart) {
            rememberHiddenTail(ic)
            return
        }
        // 不检查 probeBeforeCursor：QQ 等应用发送消息后会立即清空输入框，
        // getTextBeforeCursor 返回空字符串，此时应让 committer 回退到 fallbackBuffer 兜底。
        confirm(if (finishingInput) MnekoTrigger.FINISH_INPUT else MnekoTrigger.KEYBOARD_HIDE)
        rememberHiddenTail(ic)
    }

    fun onEditorFinished() {
        cancelFallback()
        cancelIdle()
        cancelVoiceReturn()
        committer?.onEditorFinished()
    }

    /** 打开系统语音识别前调用，标记这段时间的键盘收起不算“说完一句”。 */
    fun beginVoiceInput() {
        cancelFallback()
        cancelIdle()
        voicePending = true
    }

    /** 系统语音识别回调：先把结果上屏，再立即按情绪追加。 */
    fun onVoiceResult(text: String?) {
        voicePending = false
        val cfg = config ?: return
        if (!cfg.voice.enabled) return
        val raw = text?.trim().orEmpty()
        if (raw.isEmpty()) return
        if (service.currentInputConnection == null) return
        val value = VoiceText.compact(raw).take(cfg.voice.resultMaxChars)
        if (value.isEmpty()) return
        try {
            textCommitter(value)
        } catch (t: Throwable) {
            debugLog("voice commit failed", t)
            return
        }
        confirm(MnekoTrigger.VOICE_INPUT)
    }

    /** 当前语音配置；配置未就绪或语音关闭时返回 null。 */
    fun voiceConfig(): VoiceConfig? = config?.voice?.takeIf { it.enabled }

    private fun confirm(trigger: MnekoTrigger): Boolean {
        val c = committer ?: return false
        val info = service.currentInputEditorInfo ?: return false
        val ic = service.currentInputConnection ?: return false
        return try {
            c.onContextUpdated(buildContext(info))
            val outcome = c.confirm(trigger, AndroidCommitSink(ic))
            if (outcome.applied) {
                debugLog("applied trigger=$trigger")
                cancelFallback()
                cancelIdle()
            }
            outcome.applied
        } catch (t: Throwable) {
            debugLog("confirm failed", t)
            false
        }
    }

    /**
     * 键盘重新出现时，若光标前文本在本输入法不活跃期间被外部写入整句（典型为语音输入法），
     * 延迟一次追加，让「说完话切回本输入法」也能自动追加。
     */
    private fun scheduleVoiceReturnAppend(info: EditorInfo) {
        val cfg = config ?: return
        if (!cfg.voice.enabled) return
        val previous = lastHiddenText ?: return
        val previousPackage = lastHiddenPackage
        lastHiddenText = null
        lastHiddenPackage = ""
        if (previousPackage != info.packageName.orEmpty()) return
        val ic = service.currentInputConnection ?: return
        val current = safeBeforeCursor(ic, cfg.maxScanChars) ?: return
        if (!VoiceReturn.shouldAppend(previous, current, cfg.terminalChars)) return
        val fieldId = currentFieldId
        val runnable =
            Runnable {
                if (currentFieldId != fieldId) return@Runnable
                if (!service.isInputViewShown) return@Runnable
                confirm(MnekoTrigger.VOICE_INPUT)
            }
        voiceReturnRunnable = runnable
        handler.postDelayed(runnable, cfg.voice.returnAppendDelayMs)
    }

    private fun rememberHiddenTail(ic: InputConnection) {
        val cfg = config ?: return
        val text = safeBeforeCursor(ic, cfg.maxScanChars) ?: return
        lastHiddenText = text
        lastHiddenPackage = service.currentInputEditorInfo?.packageName.orEmpty()
    }

    private fun safeBeforeCursor(
        ic: InputConnection,
        length: Int,
    ): String? =
        try {
            ic.getTextBeforeCursor(length, 0)?.toString()
        } catch (_: Throwable) {
            null
        }

    private fun probeBeforeCursor(ic: InputConnection): String? = safeBeforeCursor(ic, PROBE_LENGTH)

    private fun scheduleFallback(cfg: MnekoConfig) {
        cancelFallback()
        cancelIdle()
        val fieldId = currentFieldId
        val runnable =
            Runnable {
                val info = service.currentInputEditorInfo ?: return@Runnable
                if (currentFieldId != fieldId) return@Runnable
                val ic = service.currentInputConnection ?: return@Runnable
                // 不检查 isInputViewShown 和 probeBeforeCursor：
                // 键盘可能已收起（如用户点发送按钮），输入框可能已被清空，
                // 让 committer 内部根据 getTextBeforeCursor 是否为空来决定是否用 fallbackBuffer 兜底。
                try {
                    committer?.onContextUpdated(buildContext(info))
                    committer?.confirm(MnekoTrigger.TERMINAL_FALLBACK, AndroidCommitSink(ic))
                } catch (t: Throwable) {
                    debugLog("fallback failed", t)
                }
            }
        fallbackRunnable = runnable
        handler.postDelayed(runnable, cfg.terminalFallbackMs)
    }

    /**
     * 停止输入一段时间后结算一次，让「不打标点」也能触发追加。
     * 拼音组字期间持续等待，避免把后缀插进未上屏的编码里。
     */
    private fun scheduleIdleFallback(cfg: MnekoConfig) {
        cancelIdle()
        val fieldId = currentFieldId
        val delay = cfg.idleFallbackMs
        val runnable =
            object : Runnable {
                override fun run() {
                    if (currentFieldId != fieldId) return
                    if (safeComposing()) {
                        handler.postDelayed(this, delay)
                        return
                    }
                    val ic = service.currentInputConnection ?: return
                    // 不检查 isInputViewShown 和 probeBeforeCursor，同 scheduleFallback
                    confirm(MnekoTrigger.IDLE_FALLBACK)
                }
            }
        idleRunnable = runnable
        handler.postDelayed(runnable, delay)
    }

    private fun cancelFallback() {
        fallbackRunnable?.let { handler.removeCallbacks(it) }
        fallbackRunnable = null
    }

    private fun cancelIdle() {
        idleRunnable?.let { handler.removeCallbacks(it) }
        idleRunnable = null
    }

    private fun cancelVoiceReturn() {
        voiceReturnRunnable?.let { handler.removeCallbacks(it) }
        voiceReturnRunnable = null
    }

    private fun buildContext(info: EditorInfo): MnekoContext =
        MnekoContext(
            inputType = info.inputType,
            imeOptions = info.imeOptions,
            packageName = info.packageName.orEmpty(),
            asciiMode = safeAsciiMode(),
            fieldInstanceId = currentFieldId,
        )

    private fun safeAsciiMode(): Boolean =
        try {
            asciiModeProvider()
        } catch (_: Throwable) {
            false
        }

    private fun safeComposing(): Boolean =
        try {
            isComposingProvider()
        } catch (_: Throwable) {
            false
        }

    private fun endsWithTerminal(
        text: String,
        cfg: MnekoConfig,
    ): Boolean {
        val last = text.lastOrNull() ?: return false
        return cfg.terminalChars.indexOf(last) >= 0
    }

    private fun debugLog(
        message: String,
        throwable: Throwable? = null,
    ) {
        if (config?.debugLog == true) Timber.d(throwable, message)
    }

    private companion object {
        const val CONFIG_ASSET = "mneko/mneko_config.json"
        const val PROBE_LENGTH = 1
    }
}
