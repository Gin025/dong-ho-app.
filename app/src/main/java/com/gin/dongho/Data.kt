package com.gin.dongho

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar

data class Alarm(
    var id: Int,
    var hour: Int,
    var minute: Int,
    var days: Int = 0,
    var label: String = "",
    var enabled: Boolean = true,
    var vibrate: Boolean = true,
    var soundOn: Boolean = true,
    var sound: String = "",
    var speak: Boolean = false,
    var snoozeOn: Boolean = true,
    var snoozeMin: Int = 5,
    var snoozeTimes: Int = 3,
    var bg: String = "",
    var typeToStop: Boolean = false,
    var skip: Long = 0L
) {
    fun repeats() = days != 0

    fun toJson(): JSONObject = JSONObject()
        .put("id", id).put("hour", hour).put("minute", minute).put("days", days)
        .put("label", label).put("enabled", enabled).put("vibrate", vibrate)
        .put("soundOn", soundOn).put("sound", sound).put("speak", speak)
        .put("snoozeOn", snoozeOn).put("snoozeMin", snoozeMin).put("snoozeTimes", snoozeTimes)
        .put("bg", bg).put("typeToStop", typeToStop).put("skip", skip)

    companion object {
        fun fromJson(o: JSONObject) = Alarm(
            o.getInt("id"), o.getInt("hour"), o.getInt("minute"), o.optInt("days", 0),
            o.optString("label", ""), o.optBoolean("enabled", true), o.optBoolean("vibrate", true),
            o.optBoolean("soundOn", true), o.optString("sound", ""), o.optBoolean("speak", false),
            o.optBoolean("snoozeOn", true), o.optInt("snoozeMin", 5), o.optInt("snoozeTimes", 3),
            o.optString("bg", ""), o.optBoolean("typeToStop", false), o.optLong("skip", 0L)
        )
    }
}

object Viet {
    private val D = arrayOf("không", "một", "hai", "ba", "bốn", "năm", "sáu", "bảy", "tám", "chín")

    fun num(n: Int): String {
        if (n < 10) return D[n]
        val t = n / 10
        val u = n % 10
        val head = if (t == 1) "mười" else D[t] + " mươi"
        if (u == 0) return head
        val tail = when {
            u == 1 && t >= 2 -> "mốt"
            u == 4 && t >= 2 -> "tư"
            u == 5 -> "lăm"
            else -> D[u]
        }
        return "$head $tail"
    }

    fun time(h: Int, m: Int): String {
        val mm = if (m < 10) "không " + D[m] else num(m)
        return "Bây giờ là " + num(h) + " giờ " + mm
    }
}

object English {
    private val ONES = arrayOf(
        "zero", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten",
        "eleven", "twelve", "thirteen", "fourteen", "fifteen", "sixteen", "seventeen", "eighteen", "nineteen"
    )
    private val TENS = arrayOf("", "", "twenty", "thirty", "forty", "fifty")

    fun num(n: Int): String {
        if (n < 20) return ONES[n]
        val t = TENS[n / 10]
        return if (n % 10 == 0) t else t + " " + ONES[n % 10]
    }

    fun time(h: Int, m: Int): String {
        val h12 = if (h % 12 == 0) 12 else h % 12
        val ap = if (h < 12) "A M" else "P M"
        val mm = when {
            m == 0 -> "o'clock"
            m < 10 -> "oh " + ONES[m]
            else -> num(m)
        }
        return "It's " + num(h12) + " " + mm + " " + ap
    }
}

object Store {
    private fun p(c: Context) = c.getSharedPreferences("dongho", Context.MODE_PRIVATE)

    fun alarms(c: Context): MutableList<Alarm> {
        val arr = JSONArray(p(c).getString("alarms", "[]") ?: "[]")
        val list = mutableListOf<Alarm>()
        for (i in 0 until arr.length()) list.add(Alarm.fromJson(arr.getJSONObject(i)))
        return list
    }

    private fun saveAlarms(c: Context, list: List<Alarm>) {
        val arr = JSONArray()
        list.sortedBy { it.hour * 60 + it.minute }.forEach { arr.put(it.toJson()) }
        p(c).edit().putString("alarms", arr.toString()).commit()
    }

    fun alarm(c: Context, id: Int): Alarm? = alarms(c).firstOrNull { it.id == id }

    fun upsert(c: Context, a: Alarm) {
        val list = alarms(c)
        val i = list.indexOfFirst { it.id == a.id }
        if (i >= 0) list[i] = a else list.add(a)
        saveAlarms(c, list)
    }

    fun delete(c: Context, id: Int) = saveAlarms(c, alarms(c).filter { it.id != id })

    fun nextId(c: Context): Int {
        val n = p(c).getInt("nextId", 1)
        p(c).edit().putInt("nextId", n + 1).commit()
        return n
    }

    fun timerCfg(c: Context): Alarm {
        val s = p(c).getString("timerCfg", null)
        val a = if (s != null) {
            try {
                Alarm.fromJson(JSONObject(s))
            } catch (e: Exception) {
                null
            }
        } else null
        return (a ?: Alarm(Scheduler.TIMER_ID, 0, 0)).also {
            it.id = Scheduler.TIMER_ID
            it.snoozeOn = false
        }
    }

    fun saveTimerCfg(c: Context, a: Alarm) {
        p(c).edit().putString("timerCfg", a.toJson().toString()).commit()
    }

    fun defCfg(c: Context): Alarm {
        val s = p(c).getString("defCfg", null) ?: return Alarm(0, 6, 0)
        return try {
            Alarm.fromJson(JSONObject(s))
        } catch (e: Exception) {
            Alarm(0, 6, 0)
        }
    }

    fun saveDefCfg(c: Context, a: Alarm) {
        p(c).edit().putString("defCfg", a.toJson().toString()).commit()
    }

    fun config(c: Context, id: Int): Alarm? = if (id == Scheduler.TIMER_ID) timerCfg(c) else alarm(c, id)

    fun cities(c: Context): MutableList<String> =
        (p(c).getString("cities", null) ?: "Asia/Seoul,Asia/Tokyo,Europe/London,America/New_York")
            .split(",").filter { it.isNotBlank() }.toMutableList()

    fun saveCities(c: Context, list: List<String>) {
        p(c).edit().putString("cities", list.joinToString(",")).commit()
    }

    fun timerEnd(c: Context) = p(c).getLong("tEnd", 0L)
    fun timerRemain(c: Context) = p(c).getLong("tRemain", 0L)
    fun timerTotal(c: Context) = p(c).getLong("tTotal", 0L)

    fun setTimer(c: Context, end: Long, remain: Long, total: Long) {
        p(c).edit().putLong("tEnd", end).putLong("tRemain", remain).putLong("tTotal", total).commit()
    }

    fun clearTimer(c: Context) = setTimer(c, 0L, 0L, 0L)

    fun getL(c: Context, k: String) = p(c).getLong(k, 0L)
    fun putL(c: Context, k: String, v: Long) {
        p(c).edit().putLong(k, v).commit()
    }

    fun getS(c: Context, k: String) = p(c).getString(k, "") ?: ""
    fun putS(c: Context, k: String, v: String) {
        p(c).edit().putString(k, v).commit()
    }

    fun flag(c: Context, k: String, def: Boolean = false) = p(c).getBoolean(k, def)
    fun setBool(c: Context, k: String, v: Boolean) {
        p(c).edit().putBoolean(k, v).commit()
    }
    fun setFlag(c: Context, k: String) {
        p(c).edit().putBoolean(k, true).commit()
    }
}

object Scheduler {
    const val TIMER_ID = -1
    private const val SNOOZE_OFFSET = 100000
    private const val TIMER_REQ = 999999

    fun dayIndex(cal: Calendar) = (cal.get(Calendar.DAY_OF_WEEK) + 5) % 7

    fun next(a: Alarm, from: Long = System.currentTimeMillis()): Long {
        val t = rawNext(a, from)
        return if (a.skip != 0L && t == a.skip) rawNext(a, t + 60_000L) else t
    }

    private fun rawNext(a: Alarm, from: Long): Long {
        val cal = Calendar.getInstance()
        cal.timeInMillis = from
        cal.set(Calendar.HOUR_OF_DAY, a.hour)
        cal.set(Calendar.MINUTE, a.minute)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        if (cal.timeInMillis <= from) cal.add(Calendar.DAY_OF_YEAR, 1)
        if (a.days != 0) {
            var guard = 0
            while (((a.days shr dayIndex(cal)) and 1) == 0 && guard < 8) {
                cal.add(Calendar.DAY_OF_YEAR, 1)
                guard++
            }
        }
        return cal.timeInMillis
    }

    private fun pi(c: Context, req: Int, id: Int, snooze: Boolean): PendingIntent {
        val i = Intent(c, AlarmReceiver::class.java)
            .setAction("com.gin.dongho.RING.$req")
            .putExtra("id", id)
            .putExtra("snooze", snooze)
        return PendingIntent.getBroadcast(
            c, req, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun set(c: Context, at: Long, op: PendingIntent) {
        val am = c.getSystemService(AlarmManager::class.java)
        val show = PendingIntent.getActivity(
            c, 0, Intent(c, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        try {
            if (Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms()) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, op)
            } else {
                am.setAlarmClock(AlarmManager.AlarmClockInfo(at, show), op)
            }
        } catch (e: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, op)
        }
    }

    fun schedule(c: Context, a: Alarm, from: Long = System.currentTimeMillis()) {
        cancel(c, a.id)
        if (a.enabled) set(c, next(a, from), pi(c, a.id, a.id, false))
        NextNotif.update(c)
    }

    fun cancel(c: Context, id: Int) {
        val am = c.getSystemService(AlarmManager::class.java)
        am.cancel(pi(c, id, id, false))
        am.cancel(pi(c, SNOOZE_OFFSET + id, id, true))
        NextNotif.update(c)
    }

    fun snooze(c: Context, id: Int, minutes: Int = 5) {
        set(c, System.currentTimeMillis() + minutes * 60_000L, pi(c, SNOOZE_OFFSET + id, id, true))
    }

    fun timer(c: Context, end: Long) = set(c, end, pi(c, TIMER_REQ, TIMER_ID, false))

    fun cancelTimer(c: Context) {
        c.getSystemService(AlarmManager::class.java).cancel(pi(c, TIMER_REQ, TIMER_ID, false))
    }

    fun all(c: Context) {
        Store.alarms(c).forEach { schedule(c, it) }
        val e = Store.timerEnd(c)
        if (e > System.currentTimeMillis()) timer(c, e) else if (e > 0) Store.clearTimer(c)
        NextNotif.update(c)
    }
}
