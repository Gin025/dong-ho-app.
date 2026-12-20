package com.gin.dongho

import android.content.Context
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import java.util.Calendar
import java.util.TimeZone

class WorldPage(a: MainActivity) : Page(a) {
    companion object {
        val CITIES = listOf(
            "Asia/Ho_Chi_Minh" to "Hà Nội / TP.HCM|Hanoi / Ho Chi Minh City",
            "Asia/Bangkok" to "Bangkok",
            "Asia/Singapore" to "Singapore",
            "Asia/Kuala_Lumpur" to "Kuala Lumpur",
            "Asia/Jakarta" to "Jakarta",
            "Asia/Manila" to "Manila",
            "Asia/Shanghai" to "Bắc Kinh|Beijing",
            "Asia/Hong_Kong" to "Hồng Kông|Hong Kong",
            "Asia/Taipei" to "Đài Bắc|Taipei",
            "Asia/Seoul" to "Seoul",
            "Asia/Tokyo" to "Tokyo",
            "Australia/Sydney" to "Sydney",
            "Asia/Kolkata" to "New Delhi",
            "Asia/Dubai" to "Dubai",
            "Europe/Moscow" to "Moscow",
            "Europe/Berlin" to "Berlin",
            "Europe/Paris" to "Paris",
            "Europe/London" to "London",
            "America/New_York" to "New York",
            "America/Toronto" to "Toronto",
            "America/Chicago" to "Chicago",
            "America/Los_Angeles" to "Los Angeles",
            "America/Sao_Paulo" to "São Paulo"
        )

        fun name(c: Context, z: String): String {
            val n = CITIES.firstOrNull { it.first == z }?.second ?: return z
            val parts = n.split("|")
            return if (parts.size > 1 && Lang.en(c)) parts[1] else parts[0]
        }
    }

    private class Row(val zone: String, val time: TextView, val diff: TextView)

    private val clock = a.tv("", 54f).apply {
        gravity = Gravity.CENTER
        typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
    }
    private val date = a.tv("", 15f, Col.SUB).apply { gravity = Gravity.CENTER }
    private val list = LinearLayout(a).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(a.dp(14), 0, a.dp(14), a.dp(14))
    }
    private val rows = mutableListOf<Row>()
    private var lastSec = -1L
    override val view: View

    init {
        val head = LinearLayout(a)
        head.orientation = LinearLayout.VERTICAL
        head.addView(clock, lp(MATCH, WRAP))
        head.addView(date, lp(MATCH, WRAP))
        val scroll = ScrollView(a)
        scroll.addView(list)
        view = a.scaffold(head, scroll, listOf(Action("+") { add() }, Action("⋮") { act.showMenu(it) }))
    }

    override fun resume() = refresh()

    private fun refresh() {
        list.removeAllViews()
        rows.clear()
        for (z in Store.cities(act)) {
            val c = act.card()
            c.orientation = LinearLayout.HORIZONTAL
            c.gravity = Gravity.CENTER_VERTICAL
            val left = LinearLayout(act)
            left.orientation = LinearLayout.VERTICAL
            left.addView(act.tv(name(act, z), 18f))
            val diff = act.tv("", 13f, Col.SUB)
            left.addView(diff)
            c.addView(left, lp(0, WRAP, 1f))
            val time = act.tv("", 34f)
            c.addView(time)
            c.setOnLongClickListener {
                AlertDialog.Builder(act)
                    .setMessage(act.tr("Bỏ " + name(act, z) + " khỏi danh sách?", "Remove " + name(act, z) + "?"))
                    .setPositiveButton(act.tr("Bỏ", "Remove")) { _, _ ->
                        Store.saveCities(act, Store.cities(act).filter { it != z })
                        refresh()
                    }
                    .setNegativeButton(act.tr("Hủy", "Cancel"), null)
                    .show()
                true
            }
            rows.add(Row(z, time, diff))
            list.addView(c, lp(MATCH, WRAP).apply { bottomMargin = act.dp(10) })
        }
        if (rows.isEmpty()) {
            val t = act.tv(act.tr("Bấm + để thêm thành phố.", "Tap + to add a city."), 16f, Col.SUB)
            t.gravity = Gravity.CENTER
            t.setPadding(0, act.dp(40), 0, 0)
            list.addView(t, lp(MATCH, WRAP))
        }
        lastSec = -1L
        tick()
    }

    override fun tick() {
        val now = System.currentTimeMillis()
        val s = now / 1000L
        if (s == lastSec) return
        lastSec = s
        val local = Calendar.getInstance()
        val lh = local.get(Calendar.HOUR_OF_DAY)
        clock.text = if (Prefs.fmt12(act)) {
            val h12 = if (lh % 12 == 0) 12 else lh % 12
            h12.toString() + ":" + two(local.get(Calendar.MINUTE)) + ":" + two(local.get(Calendar.SECOND)) +
                " " + (if (lh < 12) act.tr("SA", "AM") else act.tr("CH", "PM"))
        } else {
            two(lh) + ":" + two(local.get(Calendar.MINUTE)) + ":" + two(local.get(Calendar.SECOND))
        }
        date.text = act.formatDate(local)
        val localTz = TimeZone.getDefault()
        for (r in rows) {
            val tz = TimeZone.getTimeZone(r.zone)
            val cal = Calendar.getInstance(tz)
            r.time.text = act.hmSpan(cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE))
            val off = (tz.getOffset(now) - localTz.getOffset(now)) / 60_000
            val dayKey = cal.get(Calendar.YEAR) * 1000 + cal.get(Calendar.DAY_OF_YEAR)
            val localKey = local.get(Calendar.YEAR) * 1000 + local.get(Calendar.DAY_OF_YEAR)
            val day = when {
                dayKey > localKey -> act.tr("Ngày mai", "Tomorrow")
                dayKey < localKey -> act.tr("Hôm qua", "Yesterday")
                else -> act.tr("Hôm nay", "Today")
            }
            r.diff.text = day + ", " + offText(off)
        }
    }

    private fun offText(off: Int): String {
        if (off == 0) return act.tr("cùng giờ", "same time")
        val a = kotlin.math.abs(off)
        val h = a / 60
        val m = a % 60
        var s = ""
        if (h > 0) s += h.toString() + act.tr(" giờ", " h")
        if (m > 0) s += (if (s.isEmpty()) "" else " ") + m.toString() + act.tr(" phút", " min")
        return (if (off > 0) act.tr("nhanh hơn ", "ahead ") else act.tr("chậm hơn ", "behind ")) + s
    }

    private fun add() {
        val saved = Store.cities(act)
        val avail = CITIES.filter { it.first !in saved }
        if (avail.isEmpty()) {
            act.toast(act.tr("Đã thêm hết thành phố", "All cities added"))
            return
        }
        AlertDialog.Builder(act)
            .setTitle(act.tr("Thêm thành phố", "Add city"))
            .setItems(avail.map { name(act, it.first) }.toTypedArray()) { _, which ->
                saved.add(avail[which].first)
                Store.saveCities(act, saved)
                refresh()
            }
            .setNegativeButton(act.tr("Hủy", "Cancel"), null)
            .show()
    }
}
