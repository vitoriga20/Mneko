/*
 * SPDX-FileCopyrightText: 2025 Mneko contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.osfans.trime.mneko

import android.content.Context
import org.vosk.Model
import timber.log.Timber
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipInputStream

/**
 * 端侧离线识别模型：首次使用时把 assets 里的模型包解压到应用私有目录并加载。
 * 不联网、不依赖系统识别服务。
 */
object MnekoVoiceModel {
    private const val ASSET_ZIP = "mneko/vosk-model-cn.zip"
    private const val DIR_NAME = "mneko-vosk-model-cn"
    private const val READY_MARKER = "am/final.mdl"

    @Volatile
    private var cached: Model? = null

    fun load(context: Context): Model? {
        cached?.let { return it }
        synchronized(this) {
            cached?.let { return it }
            val dir = ensureUnpacked(context) ?: return null
            return try {
                Timber.i("Mneko voice model loading from %s", dir.absolutePath)
                Model(dir.absolutePath).also { cached = it }
            } catch (t: Throwable) {
                Timber.e(t, "Mneko voice model load failed")
                null
            }
        }
    }

    private fun ensureUnpacked(context: Context): File? {
        val dir = File(context.filesDir, DIR_NAME)
        findModelRoot(dir)?.let { return it }
        Timber.i("Mneko voice model unpacking to %s", dir.absolutePath)
        dir.deleteRecursively()
        if (!dir.mkdirs() && !dir.isDirectory) return null
        return try {
            context.assets.open(ASSET_ZIP).use { raw ->
                ZipInputStream(BufferedInputStream(raw)).use { zip ->
                    while (true) {
                        val entry = zip.nextEntry ?: break
                        val target = File(dir, entry.name)
                        if (!target.canonicalPath.startsWith(dir.canonicalPath + File.separator)) {
                            zip.closeEntry()
                            continue
                        }
                        if (entry.isDirectory) {
                            target.mkdirs()
                        } else {
                            target.parentFile?.mkdirs()
                            FileOutputStream(target).use { out -> zip.copyTo(out) }
                        }
                        zip.closeEntry()
                    }
                }
            }
            findModelRoot(dir).also {
                if (it == null) Timber.e("Mneko voice model missing marker in %s", dir.absolutePath)
            }
        } catch (t: Throwable) {
            Timber.e(t, "Mneko voice model unpack failed")
            null
        }
    }

    /** 模型根目录：直接包含 am/final.mdl，或包内有一层同名目录。 */
    private fun findModelRoot(dir: File): File? {
        if (File(dir, READY_MARKER).isFile) return dir
        return dir.listFiles()
            ?.firstOrNull { it.isDirectory && File(it, READY_MARKER).isFile }
    }
}
