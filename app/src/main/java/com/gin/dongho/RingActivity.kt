package com.gin.dongho

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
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
    private val tick = object : Runnable {
        override fun run() {
            val c = Calendar.getInstance()
            clock.text = two(c.get(Calendar.HOUR_OF_DAY)) + ":" + two(c.get(Calendar.MINUTE))
            date.text = formatDate(c)
            handler.postDelayed(this, 1000)
        }
    }

    @Suppress("DEPRECATION")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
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

        val id = intent.getIntExtra("id", 0)
        val label = intent.getStringExtra("label") ?: "Báo thức"

        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.gravity = Gravity.CENTER_HORIZONTAL
        root.setBackgroundColor(Col.BG)
        root.setPadding(dp(24), dp(24), dp(24), dp(48))

        root.addView(View(this), lp(MATCH, 0, 1f))
        root.addView(tv(label, 24f, Col.SUB).apply { gravity = Gravity.CENTER })
        clock = tv("", 88f).apply {
            gravity = Gravity.CENTER
            typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
        }
        root.addView(clock)
        date = tv("", 18f, Col.SUB).apply { gravity = Gravity.CENTER }
        root.addView(date)
        root.addView(View(this), lp(MATCH, 0, 1.4f))

        if (id != Scheduler.TIMER_ID) {
            root.addView(
                pill("Báo lại sau 5 phút", Col.BTN) { send(AlarmService.ACTION_SNOOZE) },
                lp(MATCH, WRAP).apply { bottomMargin = dp(16) }
            )
        }
        val stop = pill("Tắt", Col.RED) { send(AlarmService.ACTION_STOP) }
        stop.textSize = 22f
        stop.setPadding(dp(24), dp(22), dp(24), dp(22))
        root.addView(stop, lp(MATCH, WRAP))

        setContentView(root)
        ContextCompat.registerReceiver(
            this, done, IntentFilter(AlarmService.ACTION_DONE), ContextCompat.RECEIVER_NOT_EXPORTED
        )
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {}
        })
    }

    private fun send(action: String) {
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
