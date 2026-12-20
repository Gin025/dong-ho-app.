package com.gin.dongho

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
    private val title = a.tv("", 26f).apply { gravity = Gravity.CENTER }
    private val subtitle = a.tv("", 15f, Col.SUB).apply { gravity = Gravity.CENTER }
    private val list = LinearLayout(a).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(a.dp(14), 0, a.dp(14), a.dp(14))
    }
    private var lastSlot = -1L
    override val view: View

    init {
        val head = LinearLayout(a)
        head.orientation = LinearLayout.VERTICAL
        head.gravity = Gravity.CENTER_HORIZONTAL
        head.setPadding(a.dp(20), 0, a.dp(20), 0)
        head.addView(title, lp(MATCH, WRAP))
        head.addView(subtitle, lp(MATCH, WRAP).apply { topMargin = a.dp(8) })
        val scroll = ScrollView(a)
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
            val t = act.tv("Chưa có báo thức.\nBấm + ở góc trên để thêm.", 16f, Col.SUB)
            t.gravity = Gravity.CENTER
            t.setPadding(0, act.dp(40), 0, 0)
            list.addView(t, lp(MATCH, WRAP))
        }
        for (al in alarms) list.addView(card(al), lp(MATCH, WRAP).apply { bottomMargin = act.dp(10) })
        updateHeader()
    }

    private fun updateHeader() {
        val next = Store.alarms(act).filter { it.enabled }.minOfOrNull { Scheduler.next(it) }
        if (next == null) {
            title.text = "Tất cả báo thức đang tắt"
            subtitle.text = ""
        } else {
            title.text = untilText(next)
            subtitle.text = formatWhen(next)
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
            Store.upsert(act, al)
            Scheduler.schedule(act, al)
            if (on) act.toast(untilText(Scheduler.next(al)))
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
            return if (n.get(Calendar.DAY_OF_YEAR) == today.get(Calendar.DAY_OF_YEAR)) "Hôm nay" else "Ngày mai"
        }
        if (al.days == 0x7F) return "Hằng ngày"
        val sb = SpannableStringBuilder()
        for (i in 0..6) {
            val on = ((al.days shr i) and 1) == 1
            val st = sb.length
            sb.append(DAY_SHORT[i])
            val color = if (on) (if (al.enabled) Col.ACCENT else Col.SUB) else Col.DIM
            sb.setSpan(ForegroundColorSpan(color), st, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            if (i < 6) sb.append("  ")
        }
        return sb
    }

    private fun edit(old: Alarm?) {
        val al = old?.copy() ?: Alarm(0, 6, 0)
        val box = LinearLayout(act)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(act.dp(20), act.dp(12), act.dp(20), 0)

        val pickers = LinearLayout(act)
        pickers.orientation = LinearLayout.HORIZONTAL
        pickers.gravity = Gravity.CENTER
        val hp = act.wheel(23, al.hour)
        val mp = act.wheel(59, al.minute)
        pickers.addView(hp)
        pickers.addView(act.tv(":", 34f).apply { setPadding(act.dp(14), 0, act.dp(14), 0) })
        pickers.addView(mp)
        box.addView(pickers, lp(MATCH, WRAP))

        box.addView(act.tv("Lặp lại", 14f, Col.SUB).apply { setPadding(0, act.dp(14), 0, act.dp(8)) })
        val row = LinearLayout(act)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER
        var days = al.days
        for (i in 0..6) {
            val d = act.tv(DAY_SHORT[i], 13f, Col.TEXT, true)
            d.gravity = Gravity.CENTER
            val paint = {
                val on = ((days shr i) and 1) == 1
                d.background = roundBg(if (on) Col.ACCENT else Col.BTN, act.dp(18).toFloat())
            }
            paint()
            d.setOnClickListener {
                days = days xor (1 shl i)
                paint()
            }
            row.addView(d, lp(act.dp(34), act.dp(34)).apply { setMargins(act.dp(2), 0, act.dp(2), 0) })
        }
        box.addView(row, lp(MATCH, WRAP))

        val name = EditText(act)
        name.hint = "Tên báo thức"
        name.setText(al.label)
        name.setSingleLine()
        box.addView(name, lp(MATCH, WRAP).apply { topMargin = act.dp(14) })

        val vib = CheckBox(act)
        vib.text = "Rung"
        vib.isChecked = al.vibrate
        box.addView(vib)

        val scroll = ScrollView(act)
        scroll.addView(box)
        val b = AlertDialog.Builder(act)
            .setTitle(if (old == null) "Thêm báo thức" else "Sửa báo thức")
            .setView(scroll)
            .setNegativeButton("Hủy", null)
            .setPositiveButton("Lưu") { _, _ ->
                al.hour = hp.value
                al.minute = mp.value
                al.days = days
                al.label = name.text.toString().trim()
                al.vibrate = vib.isChecked
                al.enabled = true
                if (al.id == 0) al.id = Store.nextId(act)
                Store.upsert(act, al)
                Scheduler.schedule(act, al)
                act.toast(untilText(Scheduler.next(al)))
                refresh()
            }
        if (old != null) b.setNeutralButton("Xóa") { _, _ -> remove(al) }
        b.show()
    }

    private fun confirmDelete(al: Alarm) {
        AlertDialog.Builder(act)
            .setMessage("Xóa báo thức " + two(al.hour) + ":" + two(al.minute) + "?")
            .setPositiveButton("Xóa") { _, _ -> remove(al) }
            .setNegativeButton("Hủy", null)
            .show()
    }

    private fun remove(al: Alarm) {
        Scheduler.cancel(act, al.id)
        Store.delete(act, al.id)
        refresh()
    }
}
