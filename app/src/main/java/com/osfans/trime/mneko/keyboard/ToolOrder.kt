// SPDX-License-Identifier: GPL-3.0-or-later
package com.osfans.trime.mneko.keyboard

internal class ToolOrder(saved: String?) {
    companion object {
        val default = listOf("tools", "ime", "cat", "clip", "voice", "hide")
        val available = default + listOf("emoji", "phrases", "write", "trad", "translate", "prefs")
    }

    private val slots = (saved?.split(',') ?: default).filter { it in available }
        .distinct().take(default.size).toMutableList().apply {
            if ("tools" !in this) {
                if (size == default.size) removeAt(lastIndex)
                add(0, "tools")
            }
        }
    val items: List<String> get() = slots.toList()
    val full get() = slots.size >= default.size
    fun remove(id: String) = id != "tools" && slots.remove(id)
    fun add(id: String) = !full && id in available && id !in slots && slots.add(id)
    fun move(id: String, to: Int) {
        if (to in slots.indices && slots.remove(id)) slots.add(to, id)
    }
    fun reset() {
        slots.clear()
        slots.addAll(default)
    }
}
