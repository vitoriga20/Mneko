/*
 * SPDX-FileCopyrightText: 2025 Mneko contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.osfans.trime.mneko

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

/** 输入法服务不是 Activity，麦克风权限由透明页申请后经本对象回传。 */
object MnekoVoicePermission {
    @Volatile
    private var pending: ((Boolean) -> Unit)? = null

    fun request(
        context: Context,
        callback: (Boolean) -> Unit,
    ) {
        pending = callback
        val intent =
            Intent(context, MnekoVoicePermissionActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(intent)
        } catch (_: Throwable) {
            deliver(false)
        }
    }

    fun deliver(granted: Boolean) {
        val callback = pending
        pending = null
        callback?.invoke(granted)
    }
}

/**
 * 透明权限页：只申请录音权限，不渲染界面。
 * 权限结果通过 [MnekoVoicePermission] 回传给输入法服务。
 */
class MnekoVoicePermissionActivity : Activity() {
    private var delivered = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null) {
            finish()
            return
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            deliverAndFinish(true)
            return
        }
        try {
            ActivityCompat.requestPermissions(
                this,
                arrayOf(Manifest.permission.RECORD_AUDIO),
                REQUEST_RECORD_AUDIO,
            )
        } catch (_: Throwable) {
            deliverAndFinish(false)
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray,
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode != REQUEST_RECORD_AUDIO) return
        deliverAndFinish(grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED)
    }

    override fun onDestroy() {
        if (!delivered) {
            delivered = true
            MnekoVoicePermission.deliver(false)
        }
        super.onDestroy()
    }

    private fun deliverAndFinish(granted: Boolean) {
        if (!delivered) {
            delivered = true
            MnekoVoicePermission.deliver(granted)
        }
        finish()
    }

    private companion object {
        const val REQUEST_RECORD_AUDIO = 1
    }
}
