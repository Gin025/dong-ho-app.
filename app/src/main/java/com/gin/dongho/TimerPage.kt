package com.gin.dongho

import android.content.Intent
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout

class TimerPage(a: MainActivity) : Page(a) {
    private val IDLE = 0
    private val RUN = 1
    private val PAUSE = 2

    private val hp = a.wheel(99, 0)
    private val mp = a.wheel(59, 5)
    private val sp = a.wheel(59, 0)
    private val idleBox = LinearLayout(a)
    private val activeBox = FrameLayout(a)
    private val ring = RingView(a)
    private val remainTv = a.tv("", 50f).apply {
        gravity = Gravity.CENTER
        typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
    }
    private val totalTv = a.tv("", 15f, Col.SUB).apply { gravity = Gravity.CENTER }
    private val left = a.pill(a.tr("Hủy", "Cancel"), Col.BTN) { cancel() }
    private val right = a.pill(a.tr("Bắt đầu", "Start"), Col.ACCENT) { onRight() }
    private var lastState = -1
    private val soundSub = a.tv("", 13f, Col.ACCENT)
    override val view: View

    init {
        idleBox.orientation = LinearLayout.VERTICAL
        idleBox.gravity = Gravity.CENTER_HORIZONTAL
        val labels = LinearLayout(a)
        labels.orientation = LinearLayout.HORIZONTAL
        val pickers = LinearLayout(a)
        pickers.orientation = LinearLayout.HORIZONTAL
        pickers.gravity = Gravity.CENTER
        val names = listOf(a.tr("Giờ", "Hours"), a.tr("Phút", "Minutes"), a.tr("Giây", "Seconds"))
        val wheels = listOf(hp, mp, sp)
        for (i in 0..2) {
            labels.addView(a.tv(names[i], 14f, Col.SUB).apply { gravity = Gravity.CENTER }, lp(0, WRAP, 1f))
            pickers.addView(wheels[i], lp(0, WRAP, 1f))
        }
        idleBox.addView(labels, lp(MATCH, WRAP).apply { setMargins(a.dp(24), a.dp(20), a.dp(24), 0) })
        idleBox.addView(pickers, lp(MATCH, WRAP).apply { setMargins(a.dp(24), 0, a.dp(24), 0) })

        val presets = LinearLayout(a)
        presets.orientation = LinearLayout.HORIZONTAL
        presets.setPadding(a.dp(16), a.dp(24), a.dp(16), 0)
        for (m in listOf(1, 3, 5, 10, 15, 30, 60)) {
            val label = if (m == 60) a.tr("1 giờ", "1 hour") else m.toString() + a.tr(" phút", " min")
            val p = a.pill(label, Col.CARD) {
                hp.value = m / 60
                mp.value = m % 60
                sp.value = 0
            }
            p.textSize = 15f
            presets.addView(p, lp(WRAP, WRAP).apply { rightMargin = a.dp(8) })
        }
        val hs = HorizontalScrollView(a)
        hs.isHorizontalScrollBarEnabled = false
        hs.addView(presets)
        idleBox.addView(hs, lp(MATCH, WRAP))

        val soundCard = a.card()
        soundCard.orientation = LinearLayout.VERTICAL
        soundCard.addView(a.tv(a.tr("Âm thanh đếm giờ", "Timer sound"), 17f))
        soundCard.addView(soundSub)
        soundCard.setOnClickListener {
            act.startActivity(Intent(act, EditAlarmActivity::class.java).putExtra("timer", true))
        }
        idleBox.addView(soundCard, lp(MATCH, WRAP).apply { setMargins(a.dp(16), a.dp(20), a.dp(16), 0) })

        val inner = LinearLayout(a)
        inner.orientation = LinearLayout.VERTICAL
        inner.gravity = Gravity.CENTER
        inner.addView(remainTv)
        inner.addView(totalTv)
        val size = a.dp(280)
        activeBox.addView(ring, FrameLayout.LayoutParams(size, size, Gravity.CENTER))
        activeBox.addView(inner, FrameLayout.LayoutParams(WRAP, WRAP, Gravity.CENTER))

        val content = LinearLayout(a)
        content.orientation = LinearLayout.VERTICAL
        val middle = FrameLayout(a)
        middle.addView(idleBox, FrameLayout.LayoutParams(MATCH, WRAP, Gravity.TOP))
        middle.addView(activeBox, FrameLayout.LayoutParams(MATCH, MATCH))
        content.addView(middle, lp(MATCH, 0, 1f))
        val btns = LinearLayout(a)
        btns.orientation = LinearLayout.HORIZONTAL
        btns.setPadding(a.dp(20), a.dp(12), a.dp(20), a.dp(16))
        btns.addView(left, lp(0, WRAP, 1f).apply { rightMargin = a.dp(8) })
        btns.addView(right, lp(0, WRAP, 1f).apply { leftMargin = a.dp(8) })
        content.addView(btns, lp(MATCH, WRAP))
        view = a.scaffold(null, content, listOf(Action("⋮") { act.showMenu(it) }))
    }

    private fun state(): Int {
        val e = Store.timerEnd(act)
        if (e > 0) return if (e > System.currentTimeMillis()) RUN else IDLE
        if (Store.timerRemain(act) > 0) return PAUSE
        return IDLE
    }

    private fun onRight() {
        val now = System.currentTimeMillis()
        when (state()) {
            IDLE -> {
                val total = (hp.value * 3600L + mp.value * 60L + sp.value) * 1000L
                if (total <= 0) {
                    act.toast(act.tr("Hãy chọn thời gian trước", "Set a time first"))
                    return
                }
                Store.setTimer(act, now + total, 0L, total)
                Scheduler.timer(act, now + total)
            }
            RUN -> {
                val remain = Store.timerEnd(act) - now
                Store.setTimer(act, 0L, remain.coerceAtLeast(1L), Store.timerTotal(act))
                Scheduler.cancelTimer(act)
            }
            PAUSE -> {
                val end = now + Store.timerRemain(act)
                Store.setTimer(act, end, 0L, Store.timerTotal(act))
                Scheduler.timer(act, end)
            }
        }
        update()
    }

    private fun cancel() {
        Scheduler.cancelTimer(act)
        Store.clearTimer(act)
        update()
    }

    private fun update() {
        val st = state()
        lastState = st
        idleBox.visibility = if (st == IDLE) View.VISIBLE else View.GONE
        activeBox.visibility = if (st == IDLE) View.GONE else View.VISIBLE
        left.visibility = if (st == IDLE) View.GONE else View.VISIBLE
        when (st) {
            IDLE -> {
                right.text = act.tr("Bắt đầu", "Start")
                right.background = roundBg(Col.ACCENT, act.dp(32).toFloat())
            }
            RUN -> {
                right.text = act.tr("Tạm dừng", "Pause")
                right.background = roundBg(Col.RED, act.dp(32).toFloat())
            }
            else -> {
                right.text = act.tr("Tiếp tục", "Resume")
                right.background = roundBg(Col.ACCENT, act.dp(32).toFloat())
            }
        }
        val cfg = Store.timerCfg(act)
        val parts = mutableListOf<String>()
        if (cfg.soundOn) parts.add(act.tr("Chuông", "Sound"))
        if (cfg.speak) parts.add(act.tr("Đọc giờ", "Read time"))
        if (cfg.vibrate) parts.add(act.tr("Rung", "Vibrate"))
        soundSub.text = if (parts.isEmpty()) act.tr("Tắt hết", "All off") else parts.joinToString(", ")
        totalTv.text = act.tr("Tổng ", "Total ") + fmt(Store.timerTotal(act) / 1000L)
        tick()
    }

    private fun fmt(secs: Long): String {
        val h = secs / 3600
        val m = (secs / 60) % 60
        val s = secs % 60
        return if (h > 0) "$h:${two(m)}:${two(s)}" else "${two(m)}:${two(s)}"
    }

    override fun tick() {
        val st = state()
        if (st != lastState) {
            update()
            return
        }
        if (st == IDLE) return
        val remain = if (st == RUN) Store.timerEnd(act) - System.currentTimeMillis() else Store.timerRemain(act)
        val total = Store.timerTotal(act).coerceAtLeast(1L)
        remainTv.text = fmt((remain.coerceAtLeast(0L) + 999L) / 1000L)
        ring.progress = remain.toFloat() / total.toFloat()
    }

    override fun resume() = update()
}
