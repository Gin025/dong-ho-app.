package com.gin.dongho

import android.content.Intent
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.view.Gravity
import android.view.View
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.widget.SwitchCompat
import java.util.Calendar

class AlarmPage(a: MainActivity) : Page(a) {
    private val title = a.tv("", 28f).apply { gravity = Gravity.CENTER }
    private val subtitle = a.tv("", 15f, Col.SUB).apply { gravity = Gravity.CENTER }
    private val list = LinearLayout(a).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(a.dp(14), 0, a.dp(14), a.dp(14))
    }
    private var lastSlot = -1L
    private val scroll = ScrollView(a)
    private val cards = mutableMapOf<Int, View>()
    private var pendingFocus = 0
    override val view: View

    init {
        val head = LinearLayout(a)
        head.orientation = LinearLayout.VERTICAL
        head.gravity = Gravity.CENTER_HORIZONTAL
        head.setPadding(a.dp(20), 0, a.dp(20), 0)
        head.addView(title, lp(MATCH, WRAP))
        head.addView(subtitle, lp(MATCH, WRAP).apply { topMargin = a.dp(8) })
        scroll.addView(list)
        view = a.scaffold(head, scroll, listOf(Action("+") { edit(null) }, Action("⋮") { act.showMenu(it) }))
    }

    override fun resume() = refresh()

    override fun tick() {
        val slot = System.currentTimeMillis() / 10_000L
        if (slot != lastSlot) {
            lastSlot = slot
            updateHeader()
        }
    }

    private fun refresh() {
        list.removeAllViews()
        val alarms = Store.alarms(act)
        if (alarms.isEmpty()) {
            val t = act.tv(act.tr("Chưa có chuông báo.\nBấm + ở góc trên để thêm.", "No alarms yet.\nTap + at the top to add one."), 16f, Col.SUB)
            t.gravity = Gravity.CENTER
            t.setPadding(0, act.dp(40), 0, 0)
            list.addView(t, lp(MATCH, WRAP))
        }
        cards.clear()
        for (al in alarms) {
            val v = card(al)
            cards[al.id] = v
            list.addView(v, lp(MATCH, WRAP).apply { bottomMargin = act.dp(10) })
        }
        updateHeader()
        if (pendingFocus != 0) {
            val id = pendingFocus
            list.post { doFocus(id) }
        }
    }

    fun focus(id: Int) {
        pendingFocus = id
        list.post { doFocus(id) }
    }

    private fun doFocus(id: Int) {
        val v = cards[id] ?: return
        pendingFocus = 0
        scroll.smoothScrollTo(0, (v.top - act.dp(8)).coerceAtLeast(0))
        val old = v.background
        v.background = roundBg(0xFF3A3358.toInt(), act.dp(26).toFloat())
        v.postDelayed({ v.background = old }, 1500)
    }

    private fun updateHeader() {
        val next = Store.alarms(act).filter { it.enabled }.minOfOrNull { Scheduler.next(it) }
        if (next == null) {
            title.text = act.tr("Tất cả chuông báo\nđang tắt", "All alarms\nare off")
            subtitle.text = ""
        } else {
            title.text = act.untilText(next, true)
            subtitle.text = act.formatWhen(next)
        }
    }

    private fun card(al: Alarm): View {
        val c = act.card()
        c.orientation = LinearLayout.HORIZONTAL
        c.gravity = Gravity.CENTER_VERTICAL
        val left = LinearLayout(act)
        left.orientation = LinearLayout.VERTICAL
        if (al.label.isNotBlank()) left.addView(act.tv(al.label, 14f, Col.SUB))
        left.addView(act.tv(two(al.hour) + ":" + two(al.minute), 42f, if (al.enabled) Col.TEXT else Col.DIM))
        left.addView(act.tv(daysText(al), 14f, Col.SUB))
        c.addView(left, lp(0, WRAP, 1f))
        val sw = SwitchCompat(act)
        sw.isChecked = al.enabled
        sw.setOnCheckedChangeListener { _, on ->
            al.enabled = on
            if (on) al.skip = 0L
            Store.upsert(act, al)
            Scheduler.schedule(act, al)
            if (on) act.toast(act.untilText(Scheduler.next(al)))
            list.post { refresh() }
        }
        c.addView(sw)
        c.setOnClickListener { edit(al) }
        c.setOnLongClickListener {
            confirmDelete(al)
            true
        }
        return c
    }

    private fun daysText(al: Alarm): CharSequence {
        if (al.days == 0) {
            val n = Calendar.getInstance().apply { timeInMillis = Scheduler.next(al) }
            val today = Calendar.getInstance()
            return if (n.get(Calendar.DAY_OF_YEAR) == today.get(Calendar.DAY_OF_YEAR)) act.tr("Hôm nay", "Today") else act.tr("Ngày mai", "Tomorrow")
        }
        if (al.days == 0x7F) return act.tr("Hằng ngày", "Every day")
        val sb = SpannableStringBuilder()
        for (i in 0..6) {
            val on = ((al.days shr i) and 1) == 1
            val st = sb.length
            sb.append(act.dayShort(i))
            val color = if (on) (if (al.enabled) Col.ACCENT else Col.SUB) else Col.DIM
            sb.setSpan(ForegroundColorSpan(color), st, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            if (i < 6) sb.append("  ")
        }
        return sb
    }

    private fun edit(old: Alarm?) {
        act.startActivity(Intent(act, EditAlarmActivity::class.java).putExtra("id", old?.id ?: 0))
    }

    private fun confirmDelete(al: Alarm) {
        AlertDialog.Builder(act)
            .setMessage(act.tr("Xóa chuông báo ", "Delete alarm ") + two(al.hour) + ":" + two(al.minute) + "?")
            .setPositiveButton(act.tr("Xóa", "Delete")) { _, _ -> remove(al) }
            .setNegativeButton(act.tr("Hủy", "Cancel"), null)
            .show()
    }

    private fun remove(al: Alarm) {
        Scheduler.cancel(act, al.id)
        Store.delete(act, al.id)
        NextNotif.update(act)
        refresh()
    }
}
