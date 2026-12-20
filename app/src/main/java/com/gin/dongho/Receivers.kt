package com.gin.dongho

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val id = i.getIntExtra("id", 0)
        val snooze = i.getBooleanExtra("snooze", false)
        val label: String
        var vibrate = true
        if (id == Scheduler.TIMER_ID) {
            Store.clearTimer(c)
            label = "Hết giờ hẹn"
        } else {
            val a = Store.alarm(c, id) ?: return
            label = a.label.ifBlank { "Báo thức" }
            vibrate = a.vibrate
            if (!snooze) {
                if (a.repeats()) {
                    Scheduler.schedule(c, a, System.currentTimeMillis() + 60_000L)
                } else {
                    a.enabled = false
                    Store.upsert(c, a)
                }
            }
        }
        val s = Intent(c, AlarmService::class.java)
            .setAction(AlarmService.ACTION_RING)
            .putExtra("id", id)
            .putExtra("label", label)
            .putExtra("vibrate", vibrate)
        ContextCompat.startForegroundService(c, s)
        c.sendBroadcast(Intent(MainActivity.ACTION_REFRESH).setPackage(c.packageName))
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        Scheduler.all(c)
    }
}
