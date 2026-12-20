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

object Notifier {
    private const val CH = "next_alarm"
    private const val ID = 7

    fun enabled(c: Context) = Store.getL(c, "nextNotifOff") != 1L

    fun setEnabled(c: Context, on: Boolean) {
        Store.putL(c, "nextNotifOff", if (on) 0L else 1L)
        update(c)
    }

    fun whenText(at: Long): String {
        val c = Calendar.getInstance().apply { timeInMillis = at }
        val today = Calendar.getInstance()
        val tomorrow = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, 1) }
        val hm = two(c.get(Calendar.HOUR_OF_DAY)) + ":" + two(c.get(Calendar.MINUTE))
        fun same(a: Calendar, b: Calendar) =
            a.get(Calendar.YEAR) == b.get(Calendar.YEAR) && a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR)
        return when {
            same(c, today) -> "Hôm nay $hm"
            same(c, tomorrow) -> "Ngày mai $hm"
            else -> {
                val dow = arrayOf("", "CN", "T2", "T3", "T4", "T5", "T6", "T7")[c.get(Calendar.DAY_OF_WEEK)]
                dow + ", ngày " + c.get(Calendar.DAY_OF_MONTH) + "/" + (c.get(Calendar.MONTH) + 1) + " " + hm
            }
        }
    }

    fun update(c: Context) {
        val nm = c.getSystemService(NotificationManager::class.java)
        val next = Store.alarms(c).filter { it.enabled }.minByOrNull { Scheduler.next(it) }
        if (!enabled(c) || next == null) {
            nm.cancel(ID)
            return
        }
        val at = Scheduler.next(next)
        val ch = NotificationChannel(CH, "Chuông báo sắp tới", NotificationManager.IMPORTANCE_LOW)
        ch.setShowBadge(false)
        ch.setSound(null, null)
        ch.enableVibration(false)
        ch.lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
        nm.createNotificationChannel(ch)
        val open = PendingIntent.getActivity(
            c, 5, Intent(c, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val n = NotificationCompat.Builder(c, CH)
            .setSmallIcon(R.drawable.ic_alarm)
            .setContentTitle("Chuông báo: " + whenText(at))
            .setContentText(next.label.ifBlank { "Chuông báo sắp tới" })
            .setOngoing(true)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setContentIntent(open)
            .build()
        try {
            nm.notify(ID, n)
        } catch (e: Exception) {
        }

        val mid = Calendar.getInstance().apply {
            add(Calendar.DAY_OF_YEAR, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 5)
            set(Calendar.MILLISECOND, 0)
        }
        val pi = PendingIntent.getBroadcast(
            c, 6, Intent(c, NotifReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        try {
            c.getSystemService(AlarmManager::class.java).set(AlarmManager.RTC, mid.timeInMillis, pi)
        } catch (e: Exception) {
        }
    }
}

class NotifReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        Notifier.update(c)
    }
}
