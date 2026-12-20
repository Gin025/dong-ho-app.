package com.gin.dongho

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import java.util.Calendar

object NextNotif {
    private const val CH = "next_alarm"
    private const val ID = 2

    fun enabled(c: Context) = Store.flag(c, "nextNotif", true)

    fun shortWhen(at: Long): String {
        val c = Calendar.getInstance().apply { timeInMillis = at }
        val today = Calendar.getInstance()
        val tomorrow = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, 1) }
        val hm = two(c.get(Calendar.HOUR_OF_DAY)) + ":" + two(c.get(Calendar.MINUTE))
        fun same(a: Calendar, b: Calendar) =
            a.get(Calendar.YEAR) == b.get(Calendar.YEAR) && a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR)
        return when {
            same(c, today) -> "Hôm nay $hm"
            same(c, tomorrow) -> "Ngày mai $hm"
            else -> c.get(Calendar.DAY_OF_MONTH).toString() + "/" + (c.get(Calendar.MONTH) + 1) + " " + hm
        }
    }

    fun update(c: Context) {
        val nm = c.getSystemService(NotificationManager::class.java) ?: return
        val best = Store.alarms(c).filter { it.enabled }.minByOrNull { Scheduler.next(it) }
        if (!enabled(c) || best == null) {
            nm.cancel(ID)
            return
        }
        val at = Scheduler.next(best)
        val ch = NotificationChannel(CH, "Chuông báo tiếp theo", NotificationManager.IMPORTANCE_DEFAULT)
        ch.setSound(null, null)
        ch.enableVibration(false)
        ch.setShowBadge(false)
        ch.lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
        nm.createNotificationChannel(ch)
        val open = PendingIntent.getActivity(
            c, 10, Intent(c, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val n = NotificationCompat.Builder(c, CH)
            .setSmallIcon(R.drawable.ic_alarm)
            .setContentTitle(shortWhen(at))
            .setContentText(if (best.label.isNotBlank()) best.label else "Chuông báo tiếp theo")
            .setOngoing(true)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(open)
            .build()
        try {
            nm.notify(ID, n)
        } catch (e: Exception) {
        }
        scheduleMidnight(c)
    }

    private fun scheduleMidnight(c: Context) {
        val cal = Calendar.getInstance()
        cal.add(Calendar.DAY_OF_YEAR, 1)
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 5)
        cal.set(Calendar.MILLISECOND, 0)
        val pi = PendingIntent.getBroadcast(
            c, 20, Intent(c, RefreshReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        try {
            c.getSystemService(AlarmManager::class.java).set(AlarmManager.RTC, cal.timeInMillis, pi)
        } catch (e: Exception) {
        }
    }
}

class RefreshReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        NextNotif.update(c)
    }
}
