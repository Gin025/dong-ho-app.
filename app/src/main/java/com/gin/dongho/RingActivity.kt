package com.gin.dongho

import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import java.text.Normalizer
import java.util.Calendar

class RingActivity : AppCompatActivity() {
    private val done = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            finish()
        }
    }
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var clock: TextView
    private lateinit var date: TextView
    private lateinit var hint: TextView
    private var input: EditText? = null
    private val tick = object : Runnable {
        override fun run() {
            val c = Calendar.getInstance()
            clock.text = hmSpan(c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE))
            date.text = formatDate(c)
            val km = getSystemService(KeyguardManager::class.java)
            hint.visibility = if (km.isKeyguardLocked) View.VISIBLE else View.INVISIBLE
            handler.postDelayed(this, 1000)
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {
            when (Prefs.volKey(this)) {
                "snooze" -> {
                    if (AlarmService.snoozeAllowed) send(AlarmService.ACTION_SNOOZE)
                    return true
                }
                "stop" -> {
                    tryStop()
                    return true
                }
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    @Suppress("DEPRECATION")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Prefs.apply(this)
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val frame = FrameLayout(this)
        frame.setBackgroundColor(Col.BG)
        val bmp = loadBg(AlarmService.bgUri)
        if (bmp != null) {
            val iv = ImageView(this)
            iv.scaleType = ImageView.ScaleType.CENTER_CROP
            iv.setImageBitmap(bmp)
            frame.addView(iv, FrameLayout.LayoutParams(MATCH, MATCH))
            val shade = View(this)
            shade.setBackgroundColor(0x66000000)
            frame.addView(shade, FrameLayout.LayoutParams(MATCH, MATCH))
        }

        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.gravity = Gravity.CENTER_HORIZONTAL
        root.setPadding(dp(24), dp(24), dp(24), dp(40))

        root.addView(View(this), lp(MATCH, 0, 1f))
        root.addView(tv(AlarmService.curLabel.ifBlank { tr("Chuông báo", "Alarm") }, 24f).apply { gravity = Gravity.CENTER })
        clock = tv("", 88f).apply {
            gravity = Gravity.CENTER
            typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
        }
        root.addView(clock)
        date = tv("", 18f).apply { gravity = Gravity.CENTER }
        root.addView(date)
        root.addView(View(this), lp(MATCH, 0, 1.4f))

        if (AlarmService.snoozeAllowed) {
            root.addView(
                pill(tr("Tạm dừng " + AlarmService.snoozeMinutes + " phút", "Snooze " + AlarmService.snoozeMinutes + " min"), Col.BTN) { send(AlarmService.ACTION_SNOOZE) },
                lp(MATCH, WRAP).apply { bottomMargin = dp(16) }
            )
        }
        if (AlarmService.typeToStop) {
            root.addView(tv(tr("Gõ câu sau để tắt chuông:", "Type this phrase to dismiss:"), 15f).apply { gravity = Gravity.CENTER })
            root.addView(tv(AlarmService.phrase, 24f, Col.TEXT, true).apply {
                gravity = Gravity.CENTER
                setPadding(0, dp(6), 0, dp(10))
            })
            val e = EditText(this)
            e.setSingleLine()
            e.hint = tr("Gõ vào đây (có dấu hoặc không dấu đều được)", "Type here")
            e.setTextColor(Col.TEXT)
            e.setHintTextColor(Col.SUB)
            e.background = roundBg(0xCC2C2C2E.toInt(), dp(16).toFloat())
            e.setPadding(dp(16), dp(14), dp(16), dp(14))
            input = e
            root.addView(e, lp(MATCH, WRAP).apply { bottomMargin = dp(16) })
        }
        val stop = pill(tr("Tắt", "Dismiss"), Col.RED) { tryStop() }
        stop.textSize = 22f
        stop.setPadding(dp(24), dp(22), dp(24), dp(22))
        root.addView(stop, lp(MATCH, WRAP))
        hint = tv(tr("Cần mở khóa máy để tắt chuông", "Unlock your phone to dismiss"), 14f, Col.TEXT).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(10), 0, 0)
        }
        root.addView(hint, lp(MATCH, WRAP))

        frame.addView(root, FrameLayout.LayoutParams(MATCH, MATCH))
        setContentView(frame)
        ContextCompat.registerReceiver(
            this, done, IntentFilter(AlarmService.ACTION_DONE), ContextCompat.RECEIVER_NOT_EXPORTED
        )
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {}
        })
        if (intent.getBooleanExtra("dismiss", false)) handler.postDelayed({ tryStop() }, 400)
    }

    private fun norm(s: String): String =
        Normalizer.normalize(s, Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")
            .replace('đ', 'd').replace('Đ', 'D')
            .lowercase()
            .replace(Regex("[^a-z0-9 ]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

    private fun tryStop() {
        val e = input
        if (AlarmService.typeToStop && e != null) {
            if (norm(e.text.toString()) != norm(AlarmService.phrase)) {
                if (e.text.isNotEmpty()) toast(tr("Gõ chưa đúng, thử lại nhé", "Not quite right, try again"))
                e.requestFocus()
                val imm = getSystemService(android.view.inputmethod.InputMethodManager::class.java)
                imm?.showSoftInput(e, 0)
                return
            }
        }
        dismiss()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.getBooleanExtra("dismiss", false)) handler.postDelayed({ tryStop() }, 400)
    }

    private fun loadBg(s: String): Bitmap? {
        if (s.isBlank()) return null
        return try {
            val uri = Uri.parse(s)
            val o = BitmapFactory.Options()
            o.inJustDecodeBounds = true
            contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, o) }
            val target = resources.displayMetrics.heightPixels
            var sample = 1
            while (o.outHeight / (sample * 2) >= target && o.outWidth / (sample * 2) >= target / 3) sample *= 2
            val o2 = BitmapFactory.Options()
            o2.inSampleSize = sample
            contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, o2) }
        } catch (e: Exception) {
            null
        }
    }

    private fun dismiss() {
        val km = getSystemService(KeyguardManager::class.java)
        if (km.isKeyguardLocked) {
            km.requestDismissKeyguard(this, object : KeyguardManager.KeyguardDismissCallback() {
                override fun onDismissSucceeded() {
                    send(AlarmService.ACTION_STOP)
                }
            })
        } else {
            send(AlarmService.ACTION_STOP)
        }
    }

    private fun send(action: String) {
        AlarmService.ringing = false
        startService(Intent(this, AlarmService::class.java).setAction(action))
        finish()
    }

    override fun onResume() {
        super.onResume()
        if (!AlarmService.ringing) {
            finish()
            return
        }
        handler.post(tick)
    }

    override fun onPause() {
        super.onPause()
        handler.removeCallbacks(tick)
    }

    override fun onDestroy() {
        try {
            unregisterReceiver(done)
        } catch (e: Exception) {
        }
        super.onDestroy()
    }
}
