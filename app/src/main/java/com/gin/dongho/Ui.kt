package com.gin.dongho

import android.content.Context
import android.content.res.ColorStateList
import android.text.SpannableString
import android.text.Spanned
import android.text.style.RelativeSizeSpan
import androidx.appcompat.widget.SwitchCompat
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
    var ACCENT = 0xFF8C7DF2.toInt()
    const val RED = 0xFFF0524A.toInt()
    const val BTN = 0xFF2C2C2E.toInt()
}

const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

private val DAY_VI = arrayOf("T2", "T3", "T4", "T5", "T6", "T7", "CN")
private val DAY_EN = arrayOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
private val MON_EN = arrayOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

object Lang {
    fun mode(c: Context): String = Store.getS(c, "lang").ifBlank { "auto" }
    fun en(c: Context): Boolean = when (mode(c)) {
        "en" -> true
        "vi" -> false
        else -> Locale.getDefault().language != "vi"
    }
}

fun Context.tr(vi: String, en: String): String = if (Lang.en(this)) en else vi

fun Context.dayShort(i: Int): String = if (Lang.en(this)) DAY_EN[i] else DAY_VI[i]

fun Context.dayOfWeek(c: Calendar): String = dayShort((c.get(Calendar.DAY_OF_WEEK) + 5) % 7)

class Action(val label: String, val fn: (View) -> Unit)

val ACCENTS = intArrayOf(
    0xFF8C7DF2.toInt(), 0xFF3E91FF.toInt(), 0xFF34C759.toInt(),
    0xFFFF9F0A.toInt(), 0xFFFF6B9A.toInt(), 0xFF32C5D2.toInt()
)

object Prefs {
    fun apply(c: Context) {
        Col.ACCENT = ACCENTS[accent(c)]
    }

    fun accent(c: Context) = Store.getL(c, "accent").toInt().coerceIn(0, ACCENTS.size - 1)
    fun fmt12(c: Context) = Store.flag(c, "fmt12")
    fun rampOn(c: Context) = Store.flag(c, "rampOn", true)
    fun rampSec(c: Context) = Store.getL(c, "rampSec").toInt().let { if (it <= 0) 30 else it }
    fun ringMin(c: Context) = Store.getL(c, "ringMin").toInt().let { if (it <= 0) 5 else it }
    fun volKey(c: Context) = Store.getS(c, "volKey").ifBlank { "none" }
    fun speakEvery(c: Context) = Store.getL(c, "speakEvery").toInt().let { if (it == 0) 45 else if (it < 0) 0 else it }
    fun speakRate(c: Context) = when (Store.getS(c, "speakRate")) {
        "slow" -> 0.75f
        "fast" -> 1.3f
        else -> 1.0f
    }
    fun customPhrase(c: Context): String =
        if (Store.getS(c, "phraseMode") == "custom") Store.getS(c, "phraseCustom").trim() else ""

    fun bumpUi(c: Context) = Store.putL(c, "uiVer", Store.getL(c, "uiVer") + 1)
}

fun Context.makeSwitch(): SwitchCompat {
    val s = SwitchCompat(this)
    val states = arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf())
    s.thumbTintList = ColorStateList(states, intArrayOf(Col.TEXT, 0xFFBDBDBD.toInt()))
    s.trackTintList = ColorStateList(states, intArrayOf(Col.ACCENT, 0xFF48484A.toInt()))
    return s
}

fun Context.hm(h: Int, m: Int): String {
    if (!Prefs.fmt12(this)) return two(h) + ":" + two(m)
    val h12 = if (h % 12 == 0) 12 else h % 12
    return h12.toString() + ":" + two(m) + " " + (if (h < 12) tr("SA", "AM") else tr("CH", "PM"))
}

fun Context.hmSpan(h: Int, m: Int): CharSequence {
    val s = hm(h, m)
    if (!Prefs.fmt12(this)) return s
    val sp = SpannableString(s)
    val i = s.indexOf(' ')
    if (i > 0) sp.setSpan(RelativeSizeSpan(0.45f), i, s.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    return sp
}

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

fun Context.formatDate(c: Calendar): String =
    if (Lang.en(this)) {
        dayOfWeek(c) + ", " + MON_EN[c.get(Calendar.MONTH)] + " " + c.get(Calendar.DAY_OF_MONTH)
    } else {
        dayOfWeek(c) + ", " + c.get(Calendar.DAY_OF_MONTH) + " thg " + (c.get(Calendar.MONTH) + 1)
    }

fun Context.formatWhen(ms: Long): String {
    val c = Calendar.getInstance()
    c.timeInMillis = ms
    return formatDate(c) + ", " + hm(c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE))
}

fun Context.untilText(at: Long, newline: Boolean = false): String {
    var mins = (at - System.currentTimeMillis() + 59_999L) / 60_000L
    val d = mins / 1440
    mins %= 1440
    val h = mins / 60
    val m = mins % 60
    val en = Lang.en(this)
    val parts = mutableListOf<String>()
    if (d > 0) parts.add(if (en) "$d d" else "$d ngày")
    if (h > 0) parts.add(if (en) "$h h" else "$h giờ")
    if (m > 0) parts.add(if (en) "$m min" else "$m phút")
    val sep = if (newline) "\n" else " "
    val head = tr("Chuông báo sau", "Alarm in")
    return if (parts.isEmpty()) head + sep + tr("chưa đầy 1 phút", "less than 1 min") else head + sep + parts.joinToString(" ")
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
