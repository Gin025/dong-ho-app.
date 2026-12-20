package com.gin.dongho

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val id = i.getIntExtra("id", 0)
        val snooze = i.getBooleanExtra("snooze", false)
        if (id == Scheduler.TIMER_ID) {
            Store.clearTimer(c)
        } else {
            val a = Store.alarm(c, id) ?: return
            if (!snooze) {
                Store.putL(c, "snz_$id", 0L)
                if (a.repeats()) {
                    Scheduler.schedule(c, a, System.currentTimeMillis() + 60_000L)
                } else {
                    a.enabled = false
                    Store.upsert(c, a)
                    NextNotif.update(c)
                }
            }
        }
        val s = Intent(c, AlarmService::class.java)
            .setAction(AlarmService.ACTION_RING)
            .putExtra("id", id)
        ContextCompat.startForegroundService(c, s)
        c.sendBroadcast(Intent(MainActivity.ACTION_REFRESH).setPackage(c.packageName))
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        Scheduler.all(c)
    }
}
