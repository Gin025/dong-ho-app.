package com.gin.dongho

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
            "Asia/Ho_Chi_Minh" to "Hà Nội / TP.HCM",
            "Asia/Bangkok" to "Bangkok",
            "Asia/Singapore" to "Singapore",
            "Asia/Kuala_Lumpur" to "Kuala Lumpur",
            "Asia/Jakarta" to "Jakarta",
            "Asia/Manila" to "Manila",
            "Asia/Shanghai" to "Bắc Kinh",
            "Asia/Hong_Kong" to "Hồng Kông",
            "Asia/Taipei" to "Đài Bắc",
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

        fun name(z: String) = CITIES.firstOrNull { it.first == z }?.second ?: z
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
            left.addView(act.tv(name(z), 18f))
            val diff = act.tv("", 13f, Col.SUB)
            left.addView(diff)
            c.addView(left, lp(0, WRAP, 1f))
            val time = act.tv("", 34f)
            c.addView(time)
            c.setOnLongClickListener {
                AlertDialog.Builder(act)
                    .setMessage("Bỏ " + name(z) + " khỏi danh sách?")
                    .setPositiveButton("Bỏ") { _, _ ->
                        Store.saveCities(act, Store.cities(act).filter { it != z })
                        refresh()
                    }
                    .setNegativeButton("Hủy", null)
                    .show()
                true
            }
            rows.add(Row(z, time, diff))
            list.addView(c, lp(MATCH, WRAP).apply { bottomMargin = act.dp(10) })
        }
        if (rows.isEmpty()) {
            val t = act.tv("Bấm + để thêm thành phố.", 16f, Col.SUB)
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
        clock.text = two(local.get(Calendar.HOUR_OF_DAY)) + ":" + two(local.get(Calendar.MINUTE)) +
            ":" + two(local.get(Calendar.SECOND))
        date.text = formatDate(local)
        val localTz = TimeZone.getDefault()
        for (r in rows) {
            val tz = TimeZone.getTimeZone(r.zone)
            val cal = Calendar.getInstance(tz)
            r.time.text = two(cal.get(Calendar.HOUR_OF_DAY)) + ":" + two(cal.get(Calendar.MINUTE))
            val off = (tz.getOffset(now) - localTz.getOffset(now)) / 60_000
            val dayKey = cal.get(Calendar.YEAR) * 1000 + cal.get(Calendar.DAY_OF_YEAR)
            val localKey = local.get(Calendar.YEAR) * 1000 + local.get(Calendar.DAY_OF_YEAR)
            val day = when {
                dayKey > localKey -> "Ngày mai"
                dayKey < localKey -> "Hôm qua"
                else -> "Hôm nay"
            }
            r.diff.text = day + ", " + offText(off)
        }
    }

    private fun offText(off: Int): String {
        if (off == 0) return "cùng giờ"
        val a = kotlin.math.abs(off)
        val h = a / 60
        val m = a % 60
        var s = ""
        if (h > 0) s += "$h giờ"
        if (m > 0) s += (if (s.isEmpty()) "" else " ") + "$m phút"
        return (if (off > 0) "nhanh hơn " else "chậm hơn ") + s
    }

    private fun add() {
        val saved = Store.cities(act)
        val avail = CITIES.filter { it.first !in saved }
        if (avail.isEmpty()) {
            act.toast("Đã thêm hết thành phố")
            return
        }
        AlertDialog.Builder(act)
            .setTitle("Thêm thành phố")
            .setItems(avail.map { it.second }.toTypedArray()) { _, which ->
                saved.add(avail[which].first)
                Store.saveCities(act, saved)
                refresh()
            }
            .setNegativeButton("Hủy", null)
            .show()
    }
}
