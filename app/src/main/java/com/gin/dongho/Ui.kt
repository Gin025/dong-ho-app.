package com.gin.dongho

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.NumberPicker
import android.widget.TextView
import android.widget.Toast
import java.util.Calendar
import java.util.Locale

object Col {
    const val BG = 0xFF000000.toInt()
    const val CARD = 0xFF1E1E1E.toInt()
    const val TEXT = 0xFFFFFFFF.toInt()
    const val SUB = 0xFF9A9AA0.toInt()
    const val DIM = 0xFF5A5A5E.toInt()
    const val ACCENT = 0xFF8C7DF2.toInt()
    const val RED = 0xFFF0524A.toInt()
    const val BTN = 0xFF2C2C2E.toInt()
}

const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

val DAY_SHORT = arrayOf("T2", "T3", "T4", "T5", "T6", "T7", "CN")
private val DOW_NAME = arrayOf("", "CN", "T2", "T3", "T4", "T5", "T6", "T7")

class Action(val label: String, val fn: (View) -> Unit)

fun Context.dp(v: Int): Int = (v * resources.displayMetrics.density + 0.5f).toInt()

fun two(n: Int): String = String.format(Locale.US, "%02d", n)
fun two(n: Long): String = String.format(Locale.US, "%02d", n)

fun lp(w: Int, h: Int, weight: Float = 0f) = LinearLayout.LayoutParams(w, h, weight)

fun roundBg(color: Int, radius: Float) = GradientDrawable().apply {
    setColor(color)
    cornerRadius = radius
}

fun Context.tv(s: CharSequence = "", sp: Float = 16f, color: Int = Col.TEXT, bold: Boolean = false): TextView {
    val t = TextView(this)
    t.text = s
    t.textSize = sp
    t.setTextColor(color)
    if (bold) t.typeface = Typeface.DEFAULT_BOLD
    return t
}

fun Context.card(): LinearLayout {
    val l = LinearLayout(this)
    l.background = roundBg(Col.CARD, dp(26).toFloat())
    l.setPadding(dp(22), dp(16), dp(16), dp(16))
    return l
}

fun Context.pill(s: String, bg: Int, fg: Int = Col.TEXT, onClick: () -> Unit): TextView {
    val t = tv(s, 17f, fg, true)
    t.gravity = Gravity.CENTER
    t.background = roundBg(bg, dp(32).toFloat())
    t.setPadding(dp(20), dp(15), dp(20), dp(15))
    t.setOnClickListener { onClick() }
    return t
}

fun Context.toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()

fun Context.wheel(max: Int, v: Int): NumberPicker {
    val n = NumberPicker(this)
    n.minValue = 0
    n.maxValue = max
    n.displayedValues = Array(max + 1) { two(it) }
    n.value = v
    n.wrapSelectorWheel = true
    n.descendantFocusability = NumberPicker.FOCUS_BLOCK_DESCENDANTS
    if (Build.VERSION.SDK_INT >= 29) {
        n.setTextSize(dp(30).toFloat())
        n.setTextColor(Col.TEXT)
    }
    return n
}

fun formatDate(c: Calendar): String =
    DOW_NAME[c.get(Calendar.DAY_OF_WEEK)] + ", " + c.get(Calendar.DAY_OF_MONTH) +
        " thg " + (c.get(Calendar.MONTH) + 1)

fun formatWhen(ms: Long): String {
    val c = Calendar.getInstance()
    c.timeInMillis = ms
    return formatDate(c) + ", " + two(c.get(Calendar.HOUR_OF_DAY)) + ":" + two(c.get(Calendar.MINUTE))
}

fun untilText(at: Long, newline: Boolean = false): String {
    var mins = (at - System.currentTimeMillis() + 59_999L) / 60_000L
    val d = mins / 1440
    mins %= 1440
    val h = mins / 60
    val m = mins % 60
    val parts = mutableListOf<String>()
    if (d > 0) parts.add("$d ngày")
    if (h > 0) parts.add("$h giờ")
    if (m > 0) parts.add("$m phút")
    val sep = if (newline) "\n" else " "
    return if (parts.isEmpty()) "Chuông báo sau" + sep + "chưa đầy 1 phút" else "Chuông báo sau" + sep + parts.joinToString(" ")
}

class RingView(c: Context) : View(c) {
    var progress = 1f
        set(v) {
            field = v.coerceIn(0f, 1f)
            invalidate()
        }
    private val stroke = c.dp(10).toFloat()
    private val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = 0xFF2A2A2D.toInt()
        strokeWidth = stroke
    }
    private val fg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Col.ACCENT
        strokeWidth = stroke
        strokeCap = Paint.Cap.ROUND
    }
    private val rect = RectF()

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val size = minOf(width, height).toFloat() - stroke
        val l = (width - size) / 2f
        val t = (height - size) / 2f
        rect.set(l, t, l + size, t + size)
        canvas.drawArc(rect, 0f, 360f, false, bg)
        canvas.drawArc(rect, -90f, 360f * progress, false, fg)
    }
}

abstract class Page(val act: MainActivity) {
    abstract val view: View
    open fun tick() {}
    open fun resume() {}
}
