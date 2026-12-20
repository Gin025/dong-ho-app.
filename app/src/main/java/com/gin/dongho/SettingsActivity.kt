package com.gin.dongho

import android.app.AlarmManager
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.view.Gravity
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat

object Perms {
    private fun pkg(c: Context): Uri = Uri.parse("package:" + c.packageName)

    fun details(c: Context) = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkg(c))

    fun open(c: Context, vararg intents: Intent) {
        for (i in intents) {
            try {
                c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return
            } catch (e: Exception) {
            }
        }
        c.toast(c.tr("Không mở được. Vào Cài đặt > Ứng dụng để chỉnh.", "Could not open. Go to Settings > Apps."))
    }

    fun notifications(c: Context) = open(
        c,
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, c.packageName),
        details(c)
    )

    fun autostart(c: Context) = open(
        c,
        Intent().setComponent(
            ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity")
        ),
        Intent().setComponent(
            ComponentName("com.coloros.safecenter", "com.coloros.safecenter.permission.startup.StartupAppListActivity")
        ),
        Intent().setComponent(
            ComponentName("com.vivo.permissionmanager", "com.vivo.permissionmanager.activity.BgStartUpManagerActivity")
        ),
        details(c)
    )

    fun battery(c: Context) = open(
        c,
        Intent().setComponent(
            ComponentName("com.miui.powerkeeper", "com.miui.powerkeeper.ui.HiddenAppsConfigActivity")
        ).putExtra("package_name", c.packageName).putExtra("package_label", c.tr("Đồng hồ", "Clock")),
        Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, pkg(c)),
        details(c)
    )

    fun other(c: Context) = open(
        c,
        Intent("miui.intent.action.APP_PERM_EDITOR")
            .setClassName("com.miui.securitycenter", "com.miui.permcenter.permissions.PermissionsEditorActivity")
            .putExtra("extra_pkgname", c.packageName),
        details(c)
    )

    fun exact(c: Context) {
        if (Build.VERSION.SDK_INT >= 31) open(c, Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, pkg(c)), details(c))
        else open(c, details(c))
    }

    fun fullScreen(c: Context) {
        if (Build.VERSION.SDK_INT >= 34) open(c, Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, pkg(c)), details(c))
        else open(c, details(c))
    }

    fun notifOk(c: Context) = c.getSystemService(NotificationManager::class.java).areNotificationsEnabled()

    fun exactOk(c: Context) =
        Build.VERSION.SDK_INT < 31 || c.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

    fun fullScreenOk(c: Context) =
        Build.VERSION.SDK_INT < 34 || c.getSystemService(NotificationManager::class.java).canUseFullScreenIntent()

    fun batteryOk(c: Context) =
        c.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(c.packageName)
}

class SettingsActivity : AppCompatActivity() {
    private val refreshers = mutableListOf<() -> Unit>()
    private lateinit var body: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Prefs.apply(this)
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setBackgroundColor(Col.BG)

        val top = LinearLayout(this)
        top.orientation = LinearLayout.HORIZONTAL
        top.gravity = Gravity.CENTER_VERTICAL
        val back = tv("‹", 34f).apply {
            setPadding(dp(18), 0, dp(14), dp(4))
            setOnClickListener { finish() }
        }
        top.addView(back)
        top.addView(tv(tr("Cài đặt", "Settings"), 24f))
        root.addView(top, lp(MATCH, dp(64)))

        body = LinearLayout(this)
        body.orientation = LinearLayout.VERTICAL
        body.setPadding(dp(14), 0, dp(14), dp(24))
        val scroll = ScrollView(this)
        scroll.addView(body)
        root.addView(scroll, lp(MATCH, 0, 1f))
        setContentView(root)
        build()
    }

    override fun onResume() {
        super.onResume()
        refreshers.forEach { it() }
    }

    private fun build() {
        val en = Lang.en(this)

        val general = section(tr("Chung", "General"))
        val langModes = arrayOf("auto", "vi", "en")
        val langNames = arrayOf(tr("Tự động (theo máy)", "Automatic (phone language)"), "Tiếng Việt", "English")
        choice(general, tr("Ngôn ngữ", "Language"), langNames, { langModes.indexOf(Lang.mode(this)).coerceAtLeast(0) }) { w ->
            Store.putS(this, "lang", langModes[w])
            changedUi()
        }
        val colorNames = if (en) arrayOf("Purple", "Blue", "Green", "Orange", "Pink", "Teal")
        else arrayOf("Tím", "Xanh dương", "Xanh lá", "Cam", "Hồng", "Xanh ngọc")
        choice(general, tr("Màu chủ đạo", "Accent color"), colorNames, { Prefs.accent(this) }) { w ->
            Store.putL(this, "accent", w.toLong())
            changedUi()
        }
        toggle(
            general, tr("Định dạng 12 giờ", "12-hour format"),
            tr("Hiện giờ kiểu 6:30 SA thay vì 06:30", "Show 6:30 AM instead of 06:30"),
            { Prefs.fmt12(this) }
        ) { on ->
            Store.setBool(this, "fmt12", on)
            Prefs.bumpUi(this)
            NextNotif.update(this)
        }
        toggle(
            general, tr("Thanh thông báo cố định", "Next-alarm notification"),
            tr("Hiện chuông báo gần nhất trên thanh thông báo và màn hình khóa", "Show the next alarm in the notification bar and lock screen"),
            { NextNotif.enabled(this) }
        ) { on ->
            Store.setBool(this, "nextNotif", on)
            NextNotif.update(this)
        }

        val alarm = section(tr("Chuông báo", "Alarms"))
        link(alarm, tr("Mặc định cho chuông báo mới", "Defaults for new alarms"), {
            tr("Âm thanh, rung, tạm dừng, đọc giờ, gõ chữ để tắt", "Sound, vibration, snooze, read time, type to dismiss")
        }) {
            startActivity(Intent(this, EditAlarmActivity::class.java).putExtra("defaults", true))
        }
        toggle(
            alarm, tr("Âm lượng tăng dần", "Gradually increase volume"),
            tr("Chuông kêu nhỏ rồi to dần", "Start quiet and get louder"),
            { Prefs.rampOn(this) }
        ) { on -> Store.setBool(this, "rampOn", on) }
        val rampVals = intArrayOf(15, 30, 60)
        choice(
            alarm, tr("Thời gian tăng âm lượng", "Volume ramp time"),
            rampVals.map { it.toString() + tr(" giây", " seconds") }.toTypedArray(),
            { rampVals.indexOf(Prefs.rampSec(this)).coerceAtLeast(0) }
        ) { w -> Store.putL(this, "rampSec", rampVals[w].toLong()) }
        val ringVals = intArrayOf(1, 3, 5, 10, 15)
        choice(
            alarm, tr("Tự tắt chuông sau", "Ring duration"),
            ringVals.map { it.toString() + tr(" phút", " minutes") }.toTypedArray(),
            { ringVals.indexOf(Prefs.ringMin(this)).coerceAtLeast(0) },
            tr("Nếu chuông có Tạm dừng thì sẽ tự tạm dừng", "Snoozes automatically if snooze is on")
        ) { w -> Store.putL(this, "ringMin", ringVals[w].toLong()) }
        val volModes = arrayOf("none", "snooze", "stop")
        choice(
            alarm, tr("Nút âm lượng khi chuông kêu", "Volume buttons while ringing"),
            arrayOf(tr("Chỉnh âm lượng", "Change volume"), tr("Tạm dừng", "Snooze"), tr("Tắt chuông", "Dismiss")),
            { volModes.indexOf(Prefs.volKey(this)).coerceAtLeast(0) }
        ) { w -> Store.putS(this, "volKey", volModes[w]) }

        val speak = section(tr("Đọc giờ", "Read time aloud"))
        val everyVals = intArrayOf(30, 45, 60, -1)
        choice(
            speak, tr("Đọc lặp lại", "Repeat reading"),
            arrayOf(
                tr("Mỗi 30 giây", "Every 30 seconds"), tr("Mỗi 45 giây", "Every 45 seconds"),
                tr("Mỗi 1 phút", "Every minute"), tr("Chỉ đọc 1 lần", "Only once")
            ),
            { everyVals.indexOf(Store.getL(this, "speakEvery").toInt().let { if (it == 0) 45 else it }).coerceAtLeast(0) }
        ) { w -> Store.putL(this, "speakEvery", everyVals[w].toLong()) }
        val rateModes = arrayOf("slow", "normal", "fast")
        choice(
            speak, tr("Tốc độ đọc", "Speech rate"),
            arrayOf(tr("Chậm", "Slow"), tr("Bình thường", "Normal"), tr("Nhanh", "Fast")),
            { rateModes.indexOf(Store.getS(this, "speakRate").ifBlank { "normal" }).coerceAtLeast(1) }
        ) { w -> Store.putS(this, "speakRate", rateModes[w]) }
        link(speak, tr("Cài giọng đọc", "Text-to-speech voice"), {
            tr("Mở cài đặt giọng đọc của máy", "Open the phone's text-to-speech settings")
        }) {
            Perms.open(this, Intent("com.android.settings.TTS_SETTINGS"), Intent(Settings.ACTION_SETTINGS))
        }

        val typing = section(tr("Gõ chữ để tắt", "Type to dismiss"))
        link(typing, tr("Câu phải gõ", "Phrase to type"), {
            val c = Prefs.customPhrase(this)
            if (c.isBlank()) tr("Ngẫu nhiên", "Random") else "\"" + c + "\""
        }) { phraseDialog() }

        val perm = section(tr("Quyền và thiết lập máy", "Permissions"))
        status(perm, tr("Thông báo", "Notifications"), { Perms.notifOk(this) }) { Perms.notifications(this) }
        status(perm, tr("Báo thức chính xác", "Exact alarms"), { Perms.exactOk(this) }) { Perms.exact(this) }
        status(perm, tr("Báo thức toàn màn hình", "Full-screen alarms"), { Perms.fullScreenOk(this) }) { Perms.fullScreen(this) }
        status(perm, tr("Pin: Không hạn chế", "Battery: No restrictions"), { Perms.batteryOk(this) }) { Perms.battery(this) }
        status(perm, tr("Tự khởi động", "Autostart"), { null }) { Perms.autostart(this) }
        status(perm, tr("Màn hình khóa, cửa sổ bật lên", "Lock screen, pop-up windows"), { null }) { Perms.other(this) }

        val info = section(tr("Thông tin", "About"))
        val ver = try {
            packageManager.getPackageInfo(packageName, 0).versionName ?: ""
        } catch (e: Exception) {
            ""
        }
        link(info, tr("Phiên bản", "Version"), { ver }) {}
        link(info, tr("Kiểm tra bản mới", "Check for updates"), {
            tr("Mở trang tải bản mới nhất", "Open the latest release page")
        }) {
            Perms.open(this, Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/Gin025/dong-ho-app./releases/latest")))
        }
    }

    private fun changedUi() {
        Prefs.bumpUi(this)
        NextNotif.update(this)
        recreate()
    }

    private fun section(title: String): LinearLayout {
        body.addView(tv(title, 14f, Col.ACCENT, true).apply { setPadding(dp(10), dp(20), dp(10), dp(8)) })
        val c = card()
        c.orientation = LinearLayout.VERTICAL
        body.addView(c, lp(MATCH, WRAP))
        return c
    }

    private fun baseRow(parent: LinearLayout, title: String): Triple<LinearLayout, TextView, LinearLayout> {
        val r = LinearLayout(this)
        r.orientation = LinearLayout.HORIZONTAL
        r.gravity = Gravity.CENTER_VERTICAL
        r.setPadding(0, dp(12), 0, dp(12))
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.addView(tv(title, 17f))
        val sub = tv("", 13f, Col.ACCENT)
        col.addView(sub)
        r.addView(col, lp(0, WRAP, 1f))
        parent.addView(r, lp(MATCH, WRAP))
        return Triple(r, sub, col)
    }

    private fun toggle(parent: LinearLayout, title: String, desc: String, get: () -> Boolean, set: (Boolean) -> Unit) {
        val (r, sub, _) = baseRow(parent, title)
        sub.text = desc
        sub.setTextColor(Col.SUB)
        val sw: SwitchCompat = makeSwitch()
        r.addView(sw)
        sw.isChecked = get()
        sw.setOnCheckedChangeListener { _, on -> set(on) }
        r.setOnClickListener { sw.toggle() }
        refreshers.add { if (sw.isChecked != get()) sw.isChecked = get() }
    }

    private fun choice(
        parent: LinearLayout, title: String, names: Array<String>, cur: () -> Int,
        note: String? = null, pick: (Int) -> Unit
    ) {
        val (r, sub, col) = baseRow(parent, title)
        if (note != null) col.addView(tv(note, 12f, Col.SUB))
        val upd = { sub.text = names.getOrElse(cur()) { "" } }
        upd()
        refreshers.add(upd)
        r.setOnClickListener {
            AlertDialog.Builder(this)
                .setTitle(title)
                .setSingleChoiceItems(names, cur()) { d, w ->
                    d.dismiss()
                    pick(w)
                    upd()
                }
                .setNegativeButton(tr("Hủy", "Cancel"), null)
                .show()
        }
    }

    private fun link(parent: LinearLayout, title: String, sub: () -> String, onClick: () -> Unit) {
        val (r, s, _) = baseRow(parent, title)
        val upd = { s.text = sub() }
        upd()
        refreshers.add(upd)
        r.setOnClickListener { onClick() }
    }

    private fun status(parent: LinearLayout, title: String, ok: () -> Boolean?, onClick: () -> Unit) {
        val (r, s, _) = baseRow(parent, title)
        val upd = {
            when (ok()) {
                true -> {
                    s.text = tr("✓ Đã bật", "✓ On")
                    s.setTextColor(0xFF34C759.toInt())
                }
                false -> {
                    s.text = tr("✗ Chưa bật – bấm để bật", "✗ Off – tap to turn on")
                    s.setTextColor(Col.RED)
                }
                null -> {
                    s.text = tr("Bấm để mở và kiểm tra", "Tap to open and check")
                    s.setTextColor(Col.SUB)
                }
            }
        }
        upd()
        refreshers.add(upd)
        r.setOnClickListener { onClick() }
    }

    private fun phraseDialog() {
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(dp(22), dp(8), dp(22), 0)
        val e = EditText(this)
        e.hint = tr("Ví dụ: Dậy đi học thôi", "E.g. Time to get up")
        e.setText(Store.getS(this, "phraseCustom"))
        e.setSingleLine()
        box.addView(e, lp(MATCH, WRAP))
        box.addView(tv(tr("Để trống rồi bấm Lưu để dùng câu ngẫu nhiên.", "Leave empty and save to use random phrases."), 13f, Col.SUB))
        AlertDialog.Builder(this)
            .setTitle(tr("Câu phải gõ", "Phrase to type"))
            .setView(box)
            .setNegativeButton(tr("Hủy", "Cancel"), null)
            .setPositiveButton(tr("Lưu", "Save")) { _, _ ->
                val t = e.text.toString().trim()
                Store.putS(this, "phraseCustom", t)
                Store.putS(this, "phraseMode", if (t.isBlank()) "random" else "custom")
                refreshers.forEach { it() }
            }
            .show()
    }
}
