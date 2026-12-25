package com.gin.dongho

import android.app.KeyguardManager
import android.app.Notification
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
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import java.util.Calendar
import java.util.Locale

class AlarmService : Service() {
    companion object {
        const val ACTION_RING = "com.gin.dongho.ACTION_RING"
        const val ACTION_STOP = "com.gin.dongho.ACTION_STOP"
        const val ACTION_SNOOZE = "com.gin.dongho.ACTION_SNOOZE"
        const val ACTION_SWIPED = "com.gin.dongho.ACTION_SWIPED"
        const val ACTION_DONE = "com.gin.dongho.ACTION_DONE"
        const val CHANNEL = "alarm_ring"

        @Volatile var ringing = false
        var curId = 0
        var curLabel = ""
        var snoozeAllowed = false
        var snoozeMinutes = 5
        var bgUri = ""
        var typeToStop = false
        var phrase = ""
        private val PHRASES_EN = listOf(
            "Good morning", "Time to wake up", "I am awake", "No more snoozing",
            "Today is a great day", "Rise and shine", "Drink a glass of water", "Start a new day",
            "Open your eyes", "Get up now"
        )
        private val PHRASES = listOf(
            "Chào buổi sáng", "Dậy đi thôi", "Tôi đã thức dậy", "Không ngủ nướng nữa",
            "Hôm nay thật tuyệt", "Đi học đúng giờ", "Uống một cốc nước", "Bắt đầu ngày mới",
            "Mở mắt ra nào", "Đứng dậy ngay"
        )
    }

    private var cfg = Alarm(0, 0, 0)
    private var notif: Notification? = null
    private var player: MediaPlayer? = null
    private var ringtone: Ringtone? = null
    private var vibrator: Vibrator? = null
    private var wake: PowerManager.WakeLock? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private val handler = Handler(Looper.getMainLooper())
    private var rampVol = 1f
    private var rampStep = 0.1f
    private val rampR = object : Runnable {
        override fun run() {
            val p = player ?: return
            rampVol = (rampVol + rampStep).coerceAtMost(1f)
            try {
                p.setVolume(rampVol, rampVol)
            } catch (e: Exception) {
            }
            if (rampVol < 1f) handler.postDelayed(this, 1000)
        }
    }

    private val alarmAttrs: AudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ALARM)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()

    private val timeoutR = Runnable {
        if (canSnooze()) doSnooze() else stopAll()
    }
    private val speakR = Runnable {
        if (ringing && ttsReady) {
            pauseSound()
            speakNow()
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_RING -> ring(intent)
            ACTION_SWIPED -> swiped()
            ACTION_SNOOZE -> if (canSnooze()) doSnooze() else stopAll()
            else -> stopAll()
        }
        return START_NOT_STICKY
    }

    private fun canSnooze(): Boolean {
        if (curId == Scheduler.TIMER_ID || !cfg.snoozeOn) return false
        if (cfg.snoozeTimes <= 0) return true
        return Store.getL(this, "snz_$curId") < cfg.snoozeTimes
    }

    private fun doSnooze() {
        Store.putL(this, "snz_$curId", Store.getL(this, "snz_$curId") + 1)
        Scheduler.snooze(this, curId, cfg.snoozeMin)
        stopAll()
    }

    private fun swiped() {
        val n = notif
        val locked = getSystemService(KeyguardManager::class.java).isKeyguardLocked
        if (!ringing || n == null || (!locked && !cfg.typeToStop)) {
            stopAll()
            return
        }
        show(n)
        openRing()
    }

    private fun show(n: Notification) {
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        } else {
            startForeground(1, n)
        }
    }

    private fun ringIntent(): Intent = Intent(this, RingActivity::class.java)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION)

    private fun openRing() {
        try {
            startActivity(ringIntent())
        } catch (e: Exception) {
        }
    }

    private fun ring(i: Intent) {
        releaseAll()
        curId = i.getIntExtra("id", 0)
        cfg = Store.config(this, curId) ?: Alarm(curId, 0, 0)
        curLabel = if (curId == Scheduler.TIMER_ID) tr("Hết giờ đếm", "Time's up") else cfg.label.ifBlank { tr("Chuông báo", "Alarm") }
        snoozeAllowed = canSnooze()
        snoozeMinutes = cfg.snoozeMin
        bgUri = cfg.bg
        typeToStop = cfg.typeToStop
        phrase = Prefs.customPhrase(this).ifBlank { if (Lang.en(this)) PHRASES_EN.random() else PHRASES.random() }
        ringing = true

        val nm = getSystemService(NotificationManager::class.java)
        val ch = NotificationChannel(CHANNEL, tr("Chuông báo", "Alarm"), NotificationManager.IMPORTANCE_HIGH)
        ch.setSound(null, null)
        ch.enableVibration(false)
        ch.lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
        ch.setBypassDnd(true)
        nm.createNotificationChannel(ch)

        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val fullPi = PendingIntent.getActivity(this, 1, ringIntent(), flags)
        val dismiss = Intent(this, RingActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .putExtra("dismiss", true)
        val dismissPi = PendingIntent.getActivity(this, 4, dismiss, flags)
        val snoozePi = PendingIntent.getService(
            this, 3, Intent(this, AlarmService::class.java).setAction(ACTION_SNOOZE), flags
        )
        val swipedPi = PendingIntent.getService(
            this, 5, Intent(this, AlarmService::class.java).setAction(ACTION_SWIPED), flags
        )
        val now = Calendar.getInstance()
        val b = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_alarm)
            .setContentTitle(curLabel)
            .setContentText(two(now.get(Calendar.HOUR_OF_DAY)) + ":" + two(now.get(Calendar.MINUTE)) + " · " + tr("Mở khóa để tắt", "Unlock to dismiss"))
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setFullScreenIntent(fullPi, true)
            .setContentIntent(fullPi)
            .setDeleteIntent(swipedPi)
            .setOngoing(true)
            .setAutoCancel(false)
        if (snoozeAllowed) b.addAction(0, tr("Tạm dừng " + cfg.snoozeMin + " phút", "Snooze " + cfg.snoozeMin + " min"), snoozePi)
        b.addAction(0, tr("Tắt", "Dismiss"), dismissPi)
        val n = b.build()
        notif = n
        show(n)
        openRing()

        val pm = getSystemService(PowerManager::class.java)
        wake = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "dongho:ring").also {
            it.acquire(Prefs.ringMin(this) * 60_000L + 60_000L)
        }

        if (cfg.vibrate) startVibrate()
        when {
            cfg.speak -> startSpeech()
            cfg.soundOn -> playSound()
            !cfg.vibrate -> playSound()
        }
        handler.postDelayed(timeoutR, Prefs.ringMin(this) * 60_000L)
    }

    private fun speechText(): String {
        val c = Calendar.getInstance()
        val en = Lang.en(this)
        val t = if (en) English.time(c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE)) else Viet.time(c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE))
        return if (curId == Scheduler.TIMER_ID) {
            (if (en) "Time's up. " else "Đã hết thời gian đếm giờ. ") + t
        } else if (cfg.label.isNotBlank()) {
            t + ". " + cfg.label
        } else t
    }

    private fun startSpeech() {
        ttsReady = false
        tts = TextToSpeech(this) { st ->
            handler.post {
                if (!ringing) return@post
                val t = tts
                if (st == TextToSpeech.SUCCESS && t != null) {
                    if (Lang.en(this)) {
                        t.setLanguage(Locale.US)
                    } else {
                        val r = t.setLanguage(Locale("vi", "VN"))
                        if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) {
                            t.setLanguage(Locale("vi"))
                        }
                    }
                    t.setAudioAttributes(alarmAttrs)
                    t.setSpeechRate(Prefs.speakRate(this))
                    t.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) {}
                        override fun onDone(utteranceId: String?) {
                            handler.post { afterSpeech() }
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            handler.post { afterSpeech() }
                        }

                        override fun onError(utteranceId: String?, errorCode: Int) {
                            handler.post { afterSpeech() }
                        }
                    })
                    ttsReady = true
                    speakNow()
                } else {
                    afterSpeech()
                }
            }
        }
    }

    private fun speakNow() {
        val t = tts
        if (t == null) {
            afterSpeech()
            return
        }
        val r = t.speak(speechText(), TextToSpeech.QUEUE_FLUSH, null, "ring")
        if (r != TextToSpeech.SUCCESS) afterSpeech()
    }

    private fun afterSpeech() {
        if (!ringing) return
        if (cfg.soundOn) {
            if (player == null && ringtone == null) playSound() else resumeSound()
        }
        handler.removeCallbacks(speakR)
        val every = Prefs.speakEvery(this)
        if (ttsReady) {
            if (cfg.soundOn && every > 0) handler.postDelayed(speakR, every * 1000L)
            else if (!cfg.soundOn) handler.postDelayed(speakR, (if (every in 1..15) every else 15) * 1000L)
        }
    }

    private fun playSound() {
        val def = RingtoneManager.getActualDefaultRingtoneUri(this, RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            ?: Settings.System.DEFAULT_NOTIFICATION_URI
        val uri = if (cfg.sound.isNotBlank()) Uri.parse(cfg.sound) else def
        if (!tryPlayer(uri) && uri != def && !tryPlayer(def)) {
            try {
                val r = RingtoneManager.getRingtone(this, Settings.System.DEFAULT_ALARM_ALERT_URI)
                    ?: RingtoneManager.getRingtone(this, Settings.System.DEFAULT_RINGTONE_URI)
                if (r != null) {
                    r.audioAttributes = alarmAttrs
                    if (Build.VERSION.SDK_INT >= 28) r.isLooping = true
                    r.play()
                    ringtone = r
                }
            } catch (e: Exception) {
            }
        }
    }

    private fun tryPlayer(uri: Uri): Boolean {
        return try {
            val mp = MediaPlayer()
            mp.setAudioAttributes(alarmAttrs)
            mp.setDataSource(this, uri)
            mp.isLooping = true
            mp.prepare()
            if (Prefs.rampOn(this)) {
                rampVol = 0.1f
                rampStep = 0.9f / Prefs.rampSec(this).coerceAtLeast(1)
                mp.setVolume(rampVol, rampVol)
            }
            mp.start()
            player = mp
            if (Prefs.rampOn(this)) {
                handler.removeCallbacks(rampR)
                handler.postDelayed(rampR, 1000)
            }
            true
        } catch (e: Exception) {
            false
        }
    }

    private fun pauseSound() {
        try {
            if (player?.isPlaying == true) player?.pause()
        } catch (e: Exception) {
        }
        try {
            ringtone?.stop()
        } catch (e: Exception) {
        }
    }

    private fun resumeSound() {
        try {
            player?.start()
        } catch (e: Exception) {
        }
        try {
            ringtone?.play()
        } catch (e: Exception) {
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
        try {
            v?.vibrate(effect, alarmAttrs)
        } catch (e: Exception) {
        }
    }

    private fun releaseAll() {
        handler.removeCallbacks(timeoutR)
        handler.removeCallbacks(speakR)
        handler.removeCallbacks(rampR)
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
        try {
            tts?.stop()
            tts?.shutdown()
        } catch (e: Exception) {
        }
        tts = null
        ttsReady = false
        try {
            if (wake?.isHeld == true) wake?.release()
        } catch (e: Exception) {
        }
        wake = null
    }

    private fun stopAll() {
        ringing = false
        releaseAll()
        sendBroadcast(Intent(ACTION_DONE).setPackage(packageName))
        sendBroadcast(Intent(MainActivity.ACTION_REFRESH).setPackage(packageName))
        NextNotif.update(this)
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        ringing = false
        releaseAll()
        super.onDestroy()
    }
}
