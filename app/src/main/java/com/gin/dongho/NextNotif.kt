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
    const val ACTION_SKIP = "com.gin.dongho.SKIP_NEXT"

    fun enabled(c: Context) = Store.flag(c, "nextNotif", true)

    fun shortWhen(ctx: Context, at: Long): String {
        val c = Calendar.getInstance().apply { timeInMillis = at }
        val today = Calendar.getInstance()
        val tomorrow = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, 1) }
        val hm = two(c.get(Calendar.HOUR_OF_DAY)) + ":" + two(c.get(Calendar.MINUTE))
        fun same(a: Calendar, b: Calendar) =
            a.get(Calendar.YEAR) == b.get(Calendar.YEAR) && a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR)
        return when {
            same(c, today) -> ctx.tr("Hôm nay ", "Today ") + hm
            same(c, tomorrow) -> ctx.tr("Ngày mai ", "Tomorrow ") + hm
            else -> if (Lang.en(ctx)) (c.get(Calendar.MONTH) + 1).toString() + "/" + c.get(Calendar.DAY_OF_MONTH) + " " + hm else c.get(Calendar.DAY_OF_MONTH).toString() + "/" + (c.get(Calendar.MONTH) + 1) + " " + hm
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
        val ch = NotificationChannel(CH, c.tr("Chuông báo tiếp theo", "Next alarm"), NotificationManager.IMPORTANCE_DEFAULT)
        ch.setSound(null, null)
        ch.enableVibration(false)
        ch.setShowBadge(false)
        ch.lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
        nm.createNotificationChannel(ch)
        val open = PendingIntent.getActivity(
            c, 10,
            Intent(c, MainActivity::class.java)
                .setAction(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_LAUNCHER)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                .putExtra("focusId", best.id),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val skipPi = PendingIntent.getBroadcast(
            c, 11,
            Intent(c, RefreshReceiver::class.java).setAction(ACTION_SKIP).putExtra("id", best.id).putExtra("at", at),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val n = NotificationCompat.Builder(c, CH)
            .setSmallIcon(R.drawable.ic_alarm)
            .setContentTitle(shortWhen(c, at))
            .setContentText(if (best.label.isNotBlank()) best.label else c.tr("Chuông báo tiếp theo", "Next alarm"))
            .setOngoing(true)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(open)
            .addAction(0, if (best.repeats()) c.tr("Bỏ qua lần này", "Skip this time") else c.tr("Tắt chuông này", "Turn off"), skipPi)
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
        if (i.action == NextNotif.ACTION_SKIP) {
            val id = i.getIntExtra("id", 0)
            val at = i.getLongExtra("at", 0L)
            val a = Store.alarm(c, id)
            if (a != null && a.enabled) {
                val hm = two(a.hour) + ":" + two(a.minute)
                if (a.repeats()) {
                    a.skip = at
                    Store.upsert(c, a)
                    Scheduler.schedule(c, a)
                    c.toast(c.tr("Đã bỏ qua chuông $hm lần này", "Skipped $hm this time"))
                } else {
                    a.enabled = false
                    Store.upsert(c, a)
                    Scheduler.cancel(c, a.id)
                    c.toast(c.tr("Đã tắt chuông $hm", "Alarm $hm turned off"))
                }
                c.sendBroadcast(Intent(MainActivity.ACTION_REFRESH).setPackage(c.packageName))
            }
        }
        NextNotif.update(c)
    }
}
