package com.gin.dongho

import android.graphics.Typeface
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView

class StopwatchPage(a: MainActivity) : Page(a) {
    private val time = a.tv("00:00.00", 60f).apply {
        gravity = Gravity.CENTER
        typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
    }
    private val lapsBox = LinearLayout(a).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(a.dp(24), 0, a.dp(24), 0)
    }
    private val left = a.pill(a.tr("Vòng", "Lap"), Col.BTN) { onLeft() }
    private val right = a.pill(a.tr("Bắt đầu", "Start"), Col.ACCENT) { onRight() }

    private var running = false
    private var base = 0L
    private var startAt = 0L
    private val laps = mutableListOf<Long>()
    override val view: View

    init {
        running = Store.getL(a, "swRun") == 1L
        base = Store.getL(a, "swBase")
        startAt = Store.getL(a, "swStart")
        if (running && startAt > SystemClock.elapsedRealtime()) {
            running = false
            base = 0L
        }
        Store.getS(a, "swLaps").split(",").filter { it.isNotEmpty() }.forEach {
            it.toLongOrNull()?.let { v -> laps.add(v) }
        }

        val content = LinearLayout(a)
        content.orientation = LinearLayout.VERTICAL
        val scroll = ScrollView(a)
        scroll.addView(lapsBox)
        content.addView(scroll, lp(MATCH, 0, 1f))
        val btns = LinearLayout(a)
        btns.orientation = LinearLayout.HORIZONTAL
        btns.setPadding(a.dp(20), a.dp(12), a.dp(20), a.dp(16))
        btns.addView(left, lp(0, WRAP, 1f).apply { rightMargin = a.dp(8) })
        btns.addView(right, lp(0, WRAP, 1f).apply { leftMargin = a.dp(8) })
        content.addView(btns, lp(MATCH, WRAP))
        view = a.scaffold(time, content, listOf(Action("⋮") { act.showMenu(it) }))
        renderLaps()
        updateButtons()
    }

    private fun elapsed() = base + if (running) SystemClock.elapsedRealtime() - startAt else 0L

    private fun save() {
        Store.putL(act, "swRun", if (running) 1L else 0L)
        Store.putL(act, "swBase", base)
        Store.putL(act, "swStart", startAt)
        Store.putS(act, "swLaps", laps.joinToString(","))
    }

    private fun onRight() {
        if (running) {
            base = elapsed()
            running = false
        } else {
            startAt = SystemClock.elapsedRealtime()
            running = true
        }
        save()
        updateButtons()
    }

    private fun onLeft() {
        if (running) {
            laps.add(elapsed())
        } else {
            base = 0L
            laps.clear()
            time.text = fmt(0L)
        }
        save()
        renderLaps()
        updateButtons()
    }

    private fun updateButtons() {
        right.text = if (running) act.tr("Dừng", "Stop") else if (base > 0) act.tr("Tiếp tục", "Resume") else act.tr("Bắt đầu", "Start")
        right.background = roundBg(if (running) Col.RED else Col.ACCENT, act.dp(32).toFloat())
        left.text = if (running) act.tr("Vòng", "Lap") else act.tr("Đặt lại", "Reset")
        val can = running || base > 0
        left.isEnabled = can
        left.alpha = if (can) 1f else 0.4f
    }

    private fun renderLaps() {
        lapsBox.removeAllViews()
        if (laps.isEmpty()) return
        lapsBox.addView(row(act.tr("Vòng", "Lap"), act.tr("Thời gian vòng", "Lap time"), act.tr("Tổng", "Total"), Col.SUB, 13f))
        for (i in laps.indices.reversed()) {
            val lap = laps[i] - if (i > 0) laps[i - 1] else 0L
            lapsBox.addView(row(two(i + 1), fmt(lap), fmt(laps[i]), Col.TEXT, 17f))
        }
    }

    private fun row(a: String, b: String, c: String, color: Int, sp: Float): View {
        val r = LinearLayout(act)
        r.orientation = LinearLayout.HORIZONTAL
        r.setPadding(0, act.dp(8), 0, act.dp(8))
        r.addView(act.tv(a, sp, color), lp(0, WRAP, 0.7f))
        r.addView(act.tv(b, sp, color).apply { gravity = Gravity.CENTER }, lp(0, WRAP, 1.3f))
        r.addView(act.tv(c, sp, color).apply { gravity = Gravity.END }, lp(0, WRAP, 1f))
        return r
    }

    private fun fmt(ms: Long): String {
        val cs = (ms / 10) % 100
        val s = (ms / 1000) % 60
        val m = (ms / 60_000) % 60
        val h = ms / 3_600_000
        return if (h > 0) "$h:${two(m)}:${two(s)}.${two(cs)}" else "${two(m)}:${two(s)}.${two(cs)}"
    }

    override fun tick() {
        time.text = fmt(elapsed())
    }

    override fun resume() {
        time.text = fmt(elapsed())
    }
}
