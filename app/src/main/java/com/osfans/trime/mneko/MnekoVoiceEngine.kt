/*
 * SPDX-FileCopyrightText: 2025 Mneko contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.osfans.trime.mneko

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.osfans.trime.R
import com.osfans.trime.ime.core.TrimeInputMethodService
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer
import timber.log.Timber
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.max

/**
 * 端侧离线语音输入：长按空格开始录音，松手结束，
 * 识别结果交给 [MnekoRuntime.onVoiceResult] 上屏并做情绪追加。
 */
class MnekoVoiceEngine(
    private val service: TrimeInputMethodService,
    private val runtime: MnekoRuntime,
) {
    private val main = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor()
    private val running = AtomicBoolean(false)

    @Volatile
    private var stopRequested = false

    @Volatile
    private var cancelled = false

    private var overlay: TextView? = null

    fun stop() {
        if (running.get()) requestStop()
    }

    /** 「更多」面板里的语音键：点一下开始，再点一下结束。 */
    fun toggle() {
        if (running.get()) requestStop() else start()
    }

    fun start() {
        val voice = runtime.voiceConfig() ?: return
        if (ContextCompat.checkSelfPermission(service, Manifest.permission.RECORD_AUDIO) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            MnekoVoicePermission.request(service) { granted ->
                if (granted) main.post { start() }
            }
            return
        }
        if (!running.compareAndSet(false, true)) return
        stopRequested = false
        cancelled = false
        runtime.beginVoiceInput()
        showOverlay(R.string.mneko_voice_preparing)
        Timber.i("Mneko voice start")
        worker.execute {
            val model = MnekoVoiceModel.load(service)
            if (model == null) {
                finish(null, R.string.mneko_voice_unavailable)
                return@execute
            }
            if (stopRequested) {
                finish(null)
                return@execute
            }
            main.post { if (running.get()) showOverlay(R.string.mneko_voice_listening) }
            finish(record(model, voice))
        }
    }

    /** 长按松手：结束录音并上屏。 */
    private fun requestStop() {
        stopRequested = true
    }

    /** 收起键盘、切换输入框或服务销毁时调用：丢弃本次录音。 */
    fun cancel() {
        if (!running.get()) return
        cancelled = true
        stopRequested = true
    }

    private fun finish(
        text: String?,
        errorRes: Int? = null,
    ) {
        running.set(false)
        val value = if (cancelled) null else text
        main.post {
            hideOverlay()
            if (errorRes != null) {
                showOverlay(errorRes)
                main.postDelayed({ hideOverlay() }, ERROR_DISPLAY_MS)
            }
            runtime.onVoiceResult(value)
        }
    }

    private fun record(
        model: Model,
        voice: VoiceConfig,
    ): String? {
        val minBuffer =
            AudioRecord.getMinBufferSize(
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
            )
        if (minBuffer <= 0) return null
        val recorder =
            try {
                AudioRecord(
                    MediaRecorder.AudioSource.VOICE_RECOGNITION,
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    max(minBuffer, BUFFER_SAMPLES * 4),
                )
            } catch (t: Throwable) {
                Timber.w(t, "Mneko voice recorder init failed")
                return null
            }
        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            recorder.release()
            return null
        }
        val recognizer =
            try {
                Recognizer(model, SAMPLE_RATE.toFloat())
            } catch (t: Throwable) {
                Timber.w(t, "Mneko voice recognizer init failed")
                recorder.release()
                return null
            }
        try {
            recorder.startRecording()
            val buffer = ShortArray(BUFFER_SAMPLES)
            val startedAt = SystemClock.elapsedRealtime()
            while (!stopRequested) {
                val read = recorder.read(buffer, 0, buffer.size)
                if (read <= 0) break
                recognizer.acceptWaveForm(buffer, read)
                if (SystemClock.elapsedRealtime() - startedAt >= voice.recordMaxMs) break
            }
        } catch (t: Throwable) {
            Timber.w(t, "Mneko voice record failed")
        } finally {
            runCatching { recorder.stop() }
            recorder.release()
        }
        val json =
            try {
                recognizer.finalResult
            } catch (t: Throwable) {
                Timber.w(t, "Mneko voice result failed")
                null
            } finally {
                recognizer.close()
            } ?: return null
        val text = runCatching { JSONObject(json).optString("text") }.getOrNull().orEmpty().trim()
        return text.ifEmpty { null }
    }

    private fun showOverlay(textRes: Int) {
        main.post {
            val decor = service.window?.window?.decorView as? FrameLayout ?: return@post
            val density = service.resources.displayMetrics.density
            val view =
                overlay ?: TextView(service).apply {
                    setTextColor(Color.WHITE)
                    textSize = 15f
                    gravity = Gravity.CENTER
                    val padH = (18 * density).toInt()
                    val padV = (8 * density).toInt()
                    setPadding(padH, padV, padH, padV)
                    background =
                        GradientDrawable().apply {
                            cornerRadius = 22 * density
                            setColor(OVERLAY_BACKGROUND)
                        }
                    decor.addView(
                        this,
                        FrameLayout.LayoutParams(
                            FrameLayout.LayoutParams.WRAP_CONTENT,
                            FrameLayout.LayoutParams.WRAP_CONTENT,
                            Gravity.TOP or Gravity.CENTER_HORIZONTAL,
                        ).apply { topMargin = (8 * density).toInt() },
                    )
                }
            view.setText(textRes)
            view.visibility = View.VISIBLE
            overlay = view
        }
    }

    private fun hideOverlay() {
        main.post {
            val view = overlay ?: return@post
            overlay = null
            (view.parent as? ViewGroup)?.removeView(view)
        }
    }

    private companion object {
        /** 与 assets 里端侧模型一致，16kHz 单声道 PCM16。 */
        const val SAMPLE_RATE = 16000
        const val BUFFER_SAMPLES = 1600
        const val ERROR_DISPLAY_MS = 1600L
        const val OVERLAY_BACKGROUND = 0xE6323232.toInt()
    }
}
