/*
 * SPDX-FileCopyrightText: 2025 Mneko contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.osfans.trime.mneko

enum class InputSource(val eligible: Boolean) {
    TYPED(true), CANDIDATE(true), VOICE(true), PASTE(false), EXTERNAL(false),
}

/** Main thread only. A new event invalidates the previous send snapshot and voice callback. */
class InputSession {
    data class Task(val snapshot: EditorSnapshot, val trigger: MnekoTrigger)

    private var revision = 0L
    private var voice: Long? = null
    var pending: Task? = null
        private set

    fun cancel() {
        revision++
        pending = null
        voice = null
    }

    fun armForSend(snapshot: EditorSnapshot): Task {
        cancel()
        return Task(snapshot, MnekoTrigger.ENTER).also { pending = it }
    }

    fun take(task: Task? = pending): Task? {
        if (task == null || task !== pending) return null
        pending = null
        return task
    }

    fun beginVoice(): Long {
        cancel()
        voice = revision
        return revision
    }

    fun acceptVoice(token: Long): Boolean {
        if (voice != token) return false
        voice = null
        return true
    }
}
