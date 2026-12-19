// SPDX-License-Identifier: GPL-3.0-or-later
package com.osfans.trime.ime.toolbar

import com.osfans.trime.mneko.keyboard.ToolOrder
import android.annotation.SuppressLint
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.inputmethod.InputMethodManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.lifecycle.lifecycleScope
import com.osfans.trime.R
import com.osfans.trime.data.prefs.AppPrefs
import com.osfans.trime.data.theme.ColorManager
import com.osfans.trime.data.theme.ThemeScope
import com.osfans.trime.ime.core.TrimeInputMethodService
import com.osfans.trime.mneko.emotion.Mood
import com.osfans.trime.util.AppUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import splitties.dimensions.dp
import kotlin.math.abs
import kotlin.math.min

@SuppressLint("ClickableViewAccessibility", "SetTextI18n")
internal class KeyboardTools(
    private val ime: TrimeInputMethodService,
    private val scope: ThemeScope,
    private val route: (String) -> Unit,
) {
    private val prefs = ime.getSharedPreferences("keyboard_tools", 0)
    private val cat = AppPrefs.defaultInstance().mneko.enabled
    private val order = ToolOrder(prefs.getString("toolbar", null))
    val hand get() = prefs.getInt("hand", 0)
    private val dark get() = Color.red(scope.color("keyboard_back_color")) < 120
    private val ink get() = if (dark) 0xffe6f4ef.toInt() else 0xff162f2c.toInt()
    private val paper get() = if (dark) 0xff304543.toInt() else 0xfffcfefe.toInt()
    private val accent get() = if (dark) 0xff7cd9ce.toInt() else 0xff126f67.toInt()
    private val backgroundColor get() = if (dark) 0xff192928.toInt() else 0xffe1eae9.toInt()
    private var screen = ""
    private var page = 0
    private var work: Job? = null
    private var mic: VoiceButton? = null
    private var recording = false
    private var moodPreview: Mood? = null
    private var moodLabelView: TextView? = null
    private var catControlView: View? = null
    private val names = mapOf(
        "tools" to ("工具箱" to R.drawable.mneko_tool_kit),
        "ime" to ("输入法" to R.drawable.mneko_tool_switch),
        "cat" to ("喵语" to R.drawable.mneko_ic_fg),
        "clip" to ("剪贴板" to R.drawable.mneko_tool_clip),
        "voice" to ("语音输入" to R.drawable.mneko_tool_mic),
        "hide" to ("收起" to R.drawable.mneko_tool_down),
        "emoji" to ("表情" to R.drawable.mneko_tool_face),
        "phrases" to ("常用语" to R.drawable.mneko_tool_bolt),
        "custom" to ("定制工具栏" to R.drawable.mneko_tool_magic),
        "write" to ("手写找字" to R.drawable.mneko_tool_pen),
        "translate" to ("翻译" to R.drawable.mneko_tool_translate),
        "trad" to ("繁体输入" to 0),
        "prefs" to ("键盘设置" to R.drawable.mneko_tool_options),
        "night" to ("深色模式" to R.drawable.mneko_tool_moon),
        "size" to ("键盘调节" to R.drawable.mneko_tool_adjust),
        "hand" to ("单手模式" to R.drawable.mneko_tool_hand),
        "more" to ("更多设置" to R.drawable.mneko_tool_options),
        "back" to ("返回" to R.drawable.mneko_tool_back),
        "next" to ("翻页" to R.drawable.mneko_tool_right),
        "del" to ("删除" to R.drawable.mneko_tool_del),
    )
    private fun row(vertical: Boolean = false) = LinearLayout(ime).apply {
        orientation = if (vertical) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER
    }
    private fun LinearLayout.cell(view: View, size: Int = 0, gap: Int = 0) {
        val len = ime.dp(size)
        val weight = if (size == 0) 1f else 0f
        val params = if (orientation == LinearLayout.VERTICAL) {
            LinearLayout.LayoutParams(MATCH_PARENT, len, weight)
        } else LinearLayout.LayoutParams(len, MATCH_PARENT, weight)
        val px = ime.dp(gap)
        params.setMargins(px, px, px, px)
        addView(view, params)
    }
    private fun surface(color: Int, radius: Int = 11) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = ime.dp(radius).toFloat()
    }
    private fun label(value: String, size: Int = 14, color: Int = ink) = TextView(ime).apply {
        gravity = Gravity.CENTER
        text = value
        textSize = size.toFloat()
        includeFontPadding = false
        setTextColor(color)
    }
    private fun button(value: String, size: Int = 14, action: () -> Unit) = label(value, size).apply {
        background = surface(paper)
        setOnClickListener { action() }
    }
    private fun mascot() = object : View(ime) {
        private val image = ime.getDrawable(R.drawable.mneko_ic_fg)
        private val brush = Paint(Paint.ANTI_ALIAS_FLAG)
        override fun onDraw(canvas: Canvas) {
            val unit = min(ime.dp(32), min(height, width)) / 32f
            canvas.translate(width / 2f, height / 2f)
            canvas.scale(unit, unit)
            canvas.clipRect(-16f, -16f, 16f, 16f)
            image?.setBounds(-27, -27, 27, 27)
            image?.draw(canvas)
            if (!cat.getValue()) {
                for (x in listOf(-3.7f, .9f)) {
                    brush.color = 0xff756654.toInt()
                    canvas.drawOval(x - 3.3f, 3f, x + 3.3f, 9.5f, brush)
                    brush.color = 0xfffff6dd.toInt()
                    canvas.drawOval(x - 2.7f, 3.6f, x + 2.7f, 9f, brush)
                }
            } else {
                brush.color = accent
                brush.textSize = 12f
                canvas.drawText("♫", 6f, -5f, brush)
            }
        }
    }
    private fun catControl(): View {
        val root = row()
        val avatar = mascot()
        avatar.contentDescription = if (cat.getValue()) "关闭喵语" else "开启喵语"
        avatar.setOnClickListener { open("cat") }
        root.addView(avatar, LinearLayout.LayoutParams(ime.dp(38), MATCH_PARENT))

        val label = label(moodPreview?.let(::moodName).orEmpty(), 11, accent).apply {
            background = surface(paper, 11)
            setPadding(ime.dp(5), ime.dp(3), ime.dp(5), ime.dp(3))
            visibility = if (moodPreview == null) View.GONE else View.VISIBLE
            contentDescription = "点按修改猫猫判断的情绪"
            setOnClickListener { if (moodPreview != null) moodPicker() }
        }
        moodLabelView = label
        root.addView(label, LinearLayout.LayoutParams(ime.dp(44), MATCH_PARENT))
        catControlView = root
        return root
    }
    private fun moodName(mood: Mood): String = when (mood) {
        Mood.HAPPY -> "开心"
        Mood.CUTE -> "可爱"
        Mood.LOVE -> "喜欢"
        Mood.SHY -> "害羞"
        Mood.ANGRY -> "生气"
        Mood.SAD -> "难过"
        Mood.FEAR -> "害怕"
        Mood.PAIN -> "疼痛"
        Mood.TIRED -> "疲惫"
        Mood.SPEECHLESS -> "无奈"
        Mood.SURPRISED -> "惊讶"
        Mood.NEUTRAL -> "不确定"
    }
    fun updateMoodPreview(mood: Mood?) {
        moodPreview = mood?.takeUnless { it.isNeutral }
        moodLabelView?.let {
            it.text = moodPreview?.let(::moodName).orEmpty()
            it.visibility = if (moodPreview == null) View.GONE else View.VISIBLE
        }
        catControlView?.let {
            (it.layoutParams as? LinearLayout.LayoutParams)?.width =
                ime.dp(if (moodPreview == null) 44 else 86)
            it.requestLayout()
        }
    }
    private fun moodPicker() {
        val mood = moodPreview ?: return
        val root = sheet("mood", "猫猫猜：${moodName(mood)}")
        root.cell(label("点选你真正想表达的情绪", 12, accent), 28)
        Mood.entries.filterNot { it.isNeutral }.chunked(4).forEach { choices ->
            root.cell(row().apply {
                choices.forEach { choice ->
                    cell(button(moodName(choice), 13) {
                        if (ime.setMnekoMoodOverride(choice)) {
                            updateMoodPreview(choice)
                            close()
                        }
                    }, gap = 3)
                }
                repeat(4 - choices.size) { cell(View(ime)) }
            }, 38)
        }
        root.cell(button("这句不加颜文字", 13) {
            if (ime.setMnekoMoodOverride(null)) {
                updateMoodPreview(null)
                close()
            }
        }, 38, 2)
    }
    private fun icon(id: String): View {
        val (title, res) = names.getValue(id)
        val view = when (id) {
            "cat" -> mascot()
            "trad" -> label("繁", 21)
            else -> ImageView(ime).apply {
                setImageResource(if (id == "night" && dark) R.drawable.mneko_tool_sun else res)
                setColorFilter(ink)
                scaleType = ImageView.ScaleType.CENTER_INSIDE
            }
        }
        view.contentDescription = title
        return view
    }
    val toolbar = row()
    val panel = FrameLayout(ime).apply {
        id = View.generateViewId()
        visibility = View.GONE
        isClickable = true
    }
    init { refresh() }

    fun refresh() {
        toolbar.removeAllViews()
        mic = null
        moodLabelView = null
        catControlView = null
        val ids = order.items.toMutableList()
        if (recording && "voice" !in ids) {
            if (order.full) ids.removeAt(ids.indexOfLast { it != "tools" })
            ids.add("voice")
        }
        ids.forEach { id ->
            val v = when (id) {
                "voice" -> VoiceButton(ime, ink, accent).also {
                    mic = it
                    it.update(recording, 0f)
                }
                "cat" -> catControl()
                else -> icon(id)
            }
            if (id != "cat") v.setOnClickListener { if (toolbar.isShown) open(id) }
            toolbar.cell(v, if (id == "cat") if (moodPreview == null) 44 else 86 else 0)
        }
        if (screen.isNotEmpty()) close()
    }
    fun voice(active: Boolean, level: Float) {
        if (active != recording) {
            recording = active
            if ("voice" !in order.items) refresh()
        }
        mic?.update(active, level)
    }
    fun close() {
        work?.cancel()
        work = null
        screen = ""
        panel.visibility = View.GONE
        panel.removeAllViews()
    }
    fun back(): Boolean {
        when (screen) {
            "" -> return false
            "tools", "symbols" -> close()
            "edit" -> phrases()
            else -> toolbox(page)
        }
        return true
    }
    private fun sheet(id: String, title: String, right: View? = null): LinearLayout {
        close()
        screen = id
        panel.setBackgroundColor(backgroundColor)
        panel.visibility = View.VISIBLE
        val root = row(true)
        root.setPadding(ime.dp(9), 0, ime.dp(9), ime.dp(6))
        panel.addView(root, MATCH_PARENT, MATCH_PARENT)
        root.cell(row().apply {
            cell(icon("back").apply { setOnClickListener { back() } }, 48)
            cell(label(title, 16).apply { paint.isFakeBoldText = true })
            cell(right ?: View(ime), 48)
        }, 40)
        return root
    }
    private fun message(text: String) = Toast.makeText(ime, text, Toast.LENGTH_SHORT).show()
    private fun open(id: String) {
        if (recording && id != "voice") ime.cancelVoiceInput()
        when (id) {
            "tools" -> toolbox(0)
            "prefs" -> toolbox(1)
            "ime" -> ime.getSystemService(InputMethodManager::class.java).showInputMethodPicker()
            "hide" -> ime.requestHideSelf(0)
            "voice" -> ime.startVoiceInput()
            "cat" -> {
                cat.setValue(!cat.getValue())
                refresh()
            }
            "clip" -> {
                close()
                route("clipboard_window")
            }
            "trad" -> {
                close()
                ime.postRimeJob {
                    val traditional = getRuntimeOption("simplification")
                    setRuntimeOption("simplification", !traditional)
                    toolbar.post { message(if (traditional) "已切换到繁体" else "已切换到简体") }
                }
            }
            "more" -> {
                close()
                AppUtils.launchMainActivity(ime)
            }
            "night" -> {
                close()
                ColorManager.setColorScheme(if (dark) "default" else "mneko_night")
            }
            "size", "hand" -> sizing(id)
            "custom" -> customize()
            "write" -> handwriting()
            "emoji" -> emoji()
            "phrases" -> phrases()
            "translate" -> translate()
        }
    }

    private fun toolbox(index: Int) {
        page = index
        val next = icon("next").apply { setOnClickListener { toolbox(1 - page) } }
        val root = sheet("tools", if (index == 0) "工具箱" else "键盘设置", next)
        val rows = if (index == 0) {
            listOf(listOf("emoji","phrases","custom"), listOf("write","translate","trad"))
        } else listOf(listOf("clip","night"), listOf("size","hand","more"))
        var start = 0f
        rows.forEach { ids ->
            root.cell(row().apply {
                ids.forEach { id ->
                    cell(row(true).apply {
                        background = surface(paper, 15)
                        cell(icon(id), 32)
                        cell(label(if (id == "night" && dark) "浅色模式" else names.getValue(id).first, 13), 23)
                        setOnClickListener { open(id) }
                        setOnTouchListener { v, event ->
                            when (event.actionMasked) {
                                MotionEvent.ACTION_DOWN -> start = event.rawX
                                MotionEvent.ACTION_UP -> if (abs(event.rawX - start) > ime.dp(38)) {
                                    v.isPressed = false
                                    panel.post { if (v.isAttachedToWindow && screen == "tools") toolbox(1 - page) }
                                    return@setOnTouchListener true
                                }
                            }
                            false
                        }
                    }, gap = 4)
                }
            })
        }
        root.cell(label(if (index == 0) "●   ○" else "○   ●", 11, accent).apply {
            setOnClickListener { toolbox(1 - page) }
        }, 22)
    }

    private fun sizing(id: String) {
        val root = sheet(id, names.getValue(id).first)
        val sizes = if (id == "size") mapOf("紧凑" to 85, "标准" to 100, "舒适" to 112, "加高" to 125)
            else mapOf("左手" to -1, "双手" to 0, "右手" to 1)
        val key = if (id == "size") "height" else "hand"
        val selected = prefs.getInt(key, if (id == "size") 100 else 0)
        root.cell(row().apply {
            sizes.forEach { (name, value) ->
                cell(button(name) {
                    prefs.edit().putInt(key, value).apply()
                    close()
                    ime.resizeKeyboard()
                }.apply { if (selected == value) setTextColor(accent) }, gap = 4)
            }
        }, 65)
    }
    private fun saveOrder() {
        prefs.edit().putString("toolbar", order.items.joinToString(",")).apply()
        refresh()
        customize()
    }
    private fun customize() {
        val root = sheet("custom", "定制工具栏", label("重置", 13, accent).apply {
            setOnClickListener { order.reset(); saveOrder() }
        })
        val strip = row().apply { clipChildren = false }
        strip.background = surface(paper)
        val items = order.items
        items.forEachIndexed { index, id ->
            val item = FrameLayout(ime)
            val grip = row(true).apply {
                cell(icon(id), 30)
                cell(label(names.getValue(id).first, 10), 17)
                contentDescription = "拖动排序，" + names.getValue(id).first
            }
            item.addView(grip, MATCH_PARENT, MATCH_PARENT)
            var start = 0f
            var dest = index
            grip.setOnTouchListener { _, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        start = event.rawX
                        item.translationZ = ime.dp(6).toFloat()
                        item.background = surface(if (dark) 0xff376660.toInt() else 0xffcbf1e8.toInt())
                        strip.requestDisallowInterceptTouchEvent(true)
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = event.rawX - start
                        item.translationX = dx
                        dest = (index + .5f + dx / item.width.coerceAtLeast(1)).toInt().coerceIn(items.indices)
                        for (i in items.indices) if (i != index) {
                            val offset = when {
                                i in (index + 1)..dest -> -item.width
                                i in dest until index -> item.width
                                else -> 0
                            }
                            strip.getChildAt(i).animate().translationX(offset.toFloat()).setDuration(105).start()
                        }
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        // Never replace the view tree while Android dispatches touch/cancel.
                        strip.requestDisallowInterceptTouchEvent(false)
                        item.translationZ = 0f
                        item.background = null
                        if (event.actionMasked == MotionEvent.ACTION_UP && dest != index) {
                            val target = dest
                            panel.post {
                                if (strip.isAttachedToWindow && screen == "custom") {
                                    order.move(id, target)
                                    saveOrder()
                                }
                            }
                        } else {
                            for (i in items.indices) {
                                strip.getChildAt(i).animate().cancel()
                                strip.getChildAt(i).translationX = 0f
                            }
                        }
                    }
                }
                true
            }
            if (id != "tools") {
                val minus = label("−", 16, Color.WHITE).apply {
                    background = surface(0xffca534e.toInt(), 20)
                    contentDescription = "移除" + names.getValue(id).first
                    setOnClickListener { if (order.remove(id)) saveOrder() }
                }
                item.addView(minus, FrameLayout.LayoutParams(ime.dp(21), ime.dp(21), Gravity.TOP or Gravity.END))
            }
            strip.cell(item, gap = 1)
        }
        repeat(6 - items.size) { strip.cell(label("＋", 18, 0x66889999)) }
        root.cell(strip, 62)
        root.cell(label(if (order.full) "拖动排序 · 已满 6/6，移除后可添加" else "拖动排序 · 工具箱常驻   " + items.size + "/6", 12, accent), 25)
        val grid = row(true)
        (ToolOrder.available - items.toSet()).chunked(3).forEach { ids ->
            grid.cell(row().apply {
                ids.forEach { id ->
                    cell(button("＋ " + names.getValue(id).first, 13) {
                        if (order.add(id)) saveOrder()
                    }.apply {
                        isEnabled = !order.full
                        alpha = if (order.full) .52f else 1f
                    }, gap = 3)
                }
                repeat(3 - ids.size) { cell(View(ime)) }
            }, 41)
        }
        root.cell(ScrollView(ime).apply { addView(grid) })
    }

    fun symbols(tab: Int = 0) {
        val groups = listOf(
            "常用" to "，。？！、：；“”‘’（）～…—@#%&+-/=★♥",
            "中文" to "，。？！、；：「」『』《》【】（）…—·￥〈〉“”‘’",
            "英文" to ",.?!;:'\"()[]{}<>@#&_%/\\|~",
            "数学" to "+−×÷=≠≈±∞<>≤≥√∑π∫∠°℃‰％²³",
            "特殊" to "☆★♡♥◆◇●○◎□■▲△→←↑↓✓✕♪♫※§©®",
        )
        val root = sheet("symbols", "符号")
        root.cell(row().apply {
            groups.forEachIndexed { i, (name, _) ->
                cell(label(name, 14, if (tab == i) accent else ink).apply {
                    if (tab == i) background = surface(paper)
                    setOnClickListener { symbols(i) }
                })
            }
        }, 30)
        groups[tab].second.toList().chunked(9).forEach { chars ->
            root.cell(row().apply {
                chars.forEach { c -> cell(button(c.toString(), 19) { ime.commitText(c.toString()) }, gap = 2) }
                repeat(9 - chars.size) { cell(View(ime)) }
            })
        }
        root.cell(row().apply {
            cell(button("ABC") { close(); route("Keyboard_default") }, gap = 2)
            cell(button("123") { close(); route("Keyboard_number") }, gap = 2)
            cell(button("空格") { ime.commitText(" ") }, gap = 2)
            cell(icon("del").apply { setOnClickListener { ime.sendDownUpKeyEvent(KeyEvent.KEYCODE_DEL) } })
        }, 40)
    }
    private fun emoji() {
        val root = sheet("emoji", "表情")
        val grid = row(true)
        val faces = "😀 😄 😂 🥹 😆 😍 🥰 😘 😌 😊 🥺 🤣 🤗 😭 🙃 🤔 😎 🤩 😋 😴 🫡 😺 😸 😹 😻 😼 😽 🙀 😿 🐾 🐈 ❤️ 🧡 💚 💙 💜 🌸 🌞 🌙 ⭐ ✨ 🎉 👍 👏 🙏 👀 💪 👌 🍵 ☕ 🍰 🍀 🌻 🌈"
        faces.split(' ').chunked(7).forEach { group ->
            grid.cell(row().apply {
                group.forEach { cell(button(it, 23) { ime.commitText(it) }, gap = 2) }
                repeat(7 - group.size) { cell(View(ime)) }
            }, 46)
        }
        root.cell(ScrollView(ime).apply { addView(grid) })
    }
    private fun draft(): String {
        if (!ime.canUseTools()) return ""
        val connection = ime.currentInputConnection ?: return ""
        return runCatching {
            (connection.getSelectedText(0) ?: connection.getTextBeforeCursor(160, 0))
                ?.toString()?.substringAfterLast('\n')?.trim()?.takeIf { it.length in 1..160 }.orEmpty()
        }.getOrDefault("")
    }
    private fun phrases() {
        val root = sheet("phrases", "常用语")
        val entries = prefs.getString("phrases", null)?.let { json ->
            runCatching {
                val list = JSONArray(json)
                MutableList(list.length()) { list.getString(it) }
            }.getOrNull()
        } ?: mutableListOf("收到，谢谢！", "好的，稍后联系", "我在路上了", "到了告诉我一声")
        fun save() {
            prefs.edit().putString("phrases", JSONArray(entries).toString()).apply()
            phrases()
        }
        root.cell(button("＋  将选中文字或当前行存为常用语") {
            val text = draft()
            when {
                text.isBlank() -> message("请先在普通文本框输入或选中文字")
                text in entries -> message("这条常用语已保存")
                else -> { entries.add(0, text); save() }
            }
        }, 40, 2)
        val grid = row(true)
        entries.forEach { value ->
            grid.cell(row().apply {
                cell(button(value) { ime.pasteText(value); close() }.apply { maxLines = 2 }, gap = 2)
                cell(label("编辑", 13, accent).apply {
                    setOnClickListener {
                        val next = draft()
                        when {
                            next.isBlank() -> message("请先输入或选中替换文字")
                            next in entries -> message("这条常用语已保存")
                            else -> {
                                val editor = sheet("edit", "编辑常用语")
                                editor.cell(label(value).apply { maxLines = 2 })
                                editor.cell(label(next, 16, accent).apply { maxLines = 2 })
                                editor.cell(row().apply {
                                    cell(button("取消") { phrases() }, gap = 3)
                                    cell(button("确认替换") {
                                        entries[entries.indexOf(value)] = next
                                        save()
                                    }, gap = 3)
                                }, 44)
                            }
                        }
                    }
                }, 44)
                cell(label("删除", 13, accent).apply {
                    setOnClickListener { entries.remove(value); save() }
                }, 44)
            }, 46)
        }
        root.cell(ScrollView(ime).apply { addView(grid) })
    }
    private fun translate() {
        val root = sheet("translate", "中英翻译")
        val text = draft()
        if (text.isBlank()) {
            root.cell(label("请先输入或选中一句话，如「早上好」"))
            return
        }
        root.cell(label(text, 16).apply { maxLines = 2 })
        work = ime.lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                val source = text.trimEnd('。', '！', '？', '.', '!', '?')
                ime.assets.open("mneko/keyboard/translations.tsv").bufferedReader().useLines { lines ->
                    lines.map { it.split('\t') }.firstNotNullOfOrNull { pair ->
                        when {
                            source == pair[0] -> pair[1]
                            source.equals(pair[1].trimEnd('.', '!', '?'), true) -> pair[0]
                            else -> null
                        }
                    }
                }
            }
            if (result == null) {
                root.cell(label("离线短语库暂无匹配", 14, accent))
            } else {
                root.cell(label(result, 19, accent))
                root.cell(button("插入译文") {
                    if (draft() == text) ime.pasteText(result)
                    close()
                }, 46)
            }
        }
    }

    private fun handwriting() {
        val root = sheet("write", "手写找字")
        val results = row(true)
        fun display(strokes: List<InkStroke>) {
            work?.cancel()
            results.removeAllViews()
            if (strokes.isEmpty()) {
                results.cell(label("在左侧写一个字\n或点下方笔画", 13))
                return
            }
            work = ime.lifecycleScope.launch {
                kotlinx.coroutines.delay(90)
                val matches = withContext(Dispatchers.Default) {
                    runCatching { InkModel.get(ime.assets).recognize(strokes) }.getOrNull()
                }
                if (matches.isNullOrEmpty()) {
                    results.cell(label("未找到匹配，请重写", 12))
                    return@launch
                }
                val rows = row(true)
                matches.chunked(3).forEach { group ->
                    rows.cell(row().apply {
                        group.forEach { (c, sound) ->
                            cell(row(true).apply {
                                cell(label(c, 21), 26)
                                cell(label(sound, 12, accent), 18)
                                setOnClickListener { ime.commitText(c); close() }
                            }, gap = 1)
                        }
                        repeat(3 - group.size) { cell(View(ime)) }
                    }, 48)
                }
                results.cell(ScrollView(ime).apply { addView(rows) })
            }
        }
        val pad = InkPad(ime, ink, ::display).apply { background = surface(paper) }
        root.cell(row().apply {
            cell(pad, gap = 3)
            cell(row(true).apply {
                cell(results)
                cell(row().apply {
                    cell(button("撤一笔", 13) { pad.undo() }, gap = 2)
                    cell(button("重写", 13) { pad.clear() }, gap = 2)
                }, 37)
            })
        })
        root.cell(row().apply {
            cell(label("笔画", 13))
            "一丨丿丶乙".forEachIndexed { i, c -> cell(button(c.toString(), 20) { pad.key("hspnz"[i]) }, gap = 2) }
        }, 43)
        display(emptyList())
    }
}
