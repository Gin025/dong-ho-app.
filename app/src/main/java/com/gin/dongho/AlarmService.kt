package com.gin.dongho

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import java.util.Calendar

class AlarmService : Service() {
    companion object {
        const val ACTION_RING = "com.gin.dongho.ACTION_RING"
        const val ACTION_STOP = "com.gin.dongho.ACTION_STOP"
        const val ACTION_SNOOZE = "com.gin.dongho.ACTION_SNOOZE"
        const val ACTION_DONE = "com.gin.dongho.ACTION_DONE"
        const val CHANNEL = "alarm_ring"
        @Volatile var ringing = false
        var curId = 0
        var curLabel = ""
    }

    private var player: MediaPlayer? = null
    private var ringtone: Ringtone? = null
    private var vibrator: Vibrator? = null
    private var wake: PowerManager.WakeLock? = null
    private val handler = Handler(Looper.getMainLooper())

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_RING -> ring(intent)
            ACTION_SNOOZE -> {
                if (curId != Scheduler.TIMER_ID) Scheduler.snooze(this, curId)
                stopAll()
            }
            else -> stopAll()
        }
        return START_NOT_STICKY
    }

    private fun ring(i: Intent) {
        stopSound()
        handler.removeCallbacksAndMessages(null)
        curId = i.getIntExtra("id", 0)
        curLabel = i.getStringExtra("label") ?: "Báo thức"
        val vib = i.getBooleanExtra("vibrate", true)
        ringing = true

        val nm = getSystemService(NotificationManager::class.java)
        val ch = NotificationChannel(CHANNEL, "Chuông báo thức", NotificationManager.IMPORTANCE_HIGH)
        ch.setSound(null, null)
        ch.enableVibration(false)
        ch.lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
        ch.setBypassDnd(true)
        nm.createNotificationChannel(ch)

        val full = Intent(this, RingActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION)
            .putExtra("id", curId)
            .putExtra("label", curLabel)
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val fullPi = PendingIntent.getActivity(this, 1, full, flags)
        val stopPi = PendingIntent.getService(
            this, 2, Intent(this, AlarmService::class.java).setAction(ACTION_STOP), flags
        )
        val snoozePi = PendingIntent.getService(
            this, 3, Intent(this, AlarmService::class.java).setAction(ACTION_SNOOZE), flags
        )
        val now = Calendar.getInstance()
        val b = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_alarm)
            .setContentTitle(curLabel)
            .setContentText(two(now.get(Calendar.HOUR_OF_DAY)) + ":" + two(now.get(Calendar.MINUTE)))
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setFullScreenIntent(fullPi, true)
            .setContentIntent(fullPi)
            .setOngoing(true)
            .setAutoCancel(false)
            .addAction(0, "Tắt", stopPi)
        if (curId != Scheduler.TIMER_ID) b.addAction(0, "Báo lại 5 phút", snoozePi)
        val n = b.build()

        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        } else {
            startForeground(1, n)
        }

        try {
            startActivity(full)
        } catch (e: Exception) {
        }

        val pm = getSystemService(PowerManager::class.java)
        wake = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "dongho:ring").also {
            it.acquire(10 * 60 * 1000L)
        }

        playSound()
        if (vib) startVibrate()
        handler.postDelayed({ stopAll() }, 10 * 60 * 1000L)
    }

    private fun playSound() {
        val uri = RingtoneManager.getActualDefaultRingtoneUri(this, RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            ?: Settings.System.DEFAULT_NOTIFICATION_URI
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        try {
            val mp = MediaPlayer()
            mp.setAudioAttributes(attrs)
            mp.setDataSource(this, uri)
            mp.isLooping = true
            mp.prepare()
            mp.start()
            player = mp
        } catch (e: Exception) {
            try {
                val r = RingtoneManager.getRingtone(this, Settings.System.DEFAULT_ALARM_ALERT_URI)
                    ?: RingtoneManager.getRingtone(this, Settings.System.DEFAULT_RINGTONE_URI)
                if (r != null) {
                    r.audioAttributes = attrs
                    if (Build.VERSION.SDK_INT >= 28) r.isLooping = true
                    r.play()
                    ringtone = r
                }
            } catch (e2: Exception) {
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun startVibrate() {
        val v = if (Build.VERSION.SDK_INT >= 31) {
            getSystemService(VibratorManager::class.java).defaultVibrator
        } else {
            getSystemService(Vibrator::class.java)
        }
        vibrator = v
        val effect = VibrationEffect.createWaveform(longArrayOf(0, 800, 600), 0)
        val attrs = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build()
        try {
            v?.vibrate(effect, attrs)
        } catch (e: Exception) {
        }
    }

    private fun stopSound() {
        try {
            player?.stop()
        } catch (e: Exception) {
        }
        player?.release()
        player = null
        try {
            ringtone?.stop()
        } catch (e: Exception) {
        }
        ringtone = null
        vibrator?.cancel()
        vibrator = null
    }

    private fun stopAll() {
        stopSound()
        handler.removeCallbacksAndMessages(null)
        ringing = false
        try {
            if (wake?.isHeld == true) wake?.release()
        } catch (e: Exception) {
        }
        wake = null
        sendBroadcast(Intent(ACTION_DONE).setPackage(packageName))
        sendBroadcast(Intent(MainActivity.ACTION_REFRESH).setPackage(packageName))
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        stopSound()
        handler.removeCallbacksAndMessages(null)
        ringing = false
        super.onDestroy()
    }
}
