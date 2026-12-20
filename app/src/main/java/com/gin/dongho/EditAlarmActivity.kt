package com.gin.dongho

import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.NumberPicker
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat
import androidx.core.content.IntentCompat
import java.util.Calendar

class EditAlarmActivity : AppCompatActivity() {
    private lateinit var al: Alarm
    private var isTimer = false
    private var isDefaults = false
    private var hp: NumberPicker? = null
    private var mp: NumberPicker? = null
    private var name: EditText? = null
    private var dateTv: TextView? = null
    private val dayViews = mutableListOf<TextView>()

    private lateinit var soundSub: TextView
    private lateinit var soundSw: SwitchCompat
    private lateinit var speakSw: SwitchCompat
    private lateinit var vibSw: SwitchCompat
    private lateinit var typeSw: SwitchCompat
    private var snzSub: TextView? = null
    private var snzSw: SwitchCompat? = null
    private lateinit var bgSub: TextView

    private val pickRingtone = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode == RESULT_OK) {
            val data = r.data
            val u = if (data != null) {
                IntentCompat.getParcelableExtra(data, RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java)
            } else null
            al.sound = u?.toString() ?: ""
            al.soundOn = true
            refreshRows()
        }
    }
    private val pickAudio = registerForActivityResult(ActivityResultContracts.OpenDocument()) { u ->
        if (u != null) {
            persist(u)
            al.sound = u.toString()
            al.soundOn = true
            refreshRows()
        }
    }
    private val pickImage = registerForActivityResult(ActivityResultContracts.OpenDocument()) { u ->
        if (u != null) {
            persist(u)
            al.bg = u.toString()
            refreshRows()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Prefs.apply(this)
        isTimer = intent.getBooleanExtra("timer", false)
        isDefaults = intent.getBooleanExtra("defaults", false)
        val id = intent.getIntExtra("id", 0)
        al = when {
            isTimer -> Store.timerCfg(this)
            isDefaults -> Store.defCfg(this)
            id != 0 -> Store.alarm(this, id)?.copy() ?: newAlarm()
            else -> newAlarm()
        }

        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setBackgroundColor(Col.BG)

        val body = LinearLayout(this)
        body.orientation = LinearLayout.VERTICAL
        body.setPadding(dp(14), 0, dp(14), dp(14))

        if (isTimer || isDefaults) {
            body.addView(tv(if (isTimer) tr("Âm thanh đếm giờ", "Timer sound") else tr("Mặc định cho chuông báo mới", "Defaults for new alarms"), 26f).apply {
                setPadding(dp(10), dp(28), dp(10), dp(20))
            })
        } else {
            val wheels = LinearLayout(this)
            wheels.orientation = LinearLayout.HORIZONTAL
            wheels.gravity = Gravity.CENTER
            val h = wheel(23, al.hour)
            val m = wheel(59, al.minute)
            if (android.os.Build.VERSION.SDK_INT >= 29) {
                h.setTextSize(dp(46).toFloat())
                m.setTextSize(dp(46).toFloat())
            }
            h.setOnValueChangedListener { _, _, _ -> updateDate() }
            m.setOnValueChangedListener { _, _, _ -> updateDate() }
            wheels.addView(h, lp(dp(110), dp(230)))
            wheels.addView(tv(":", 44f).apply { setPadding(dp(16), 0, dp(16), dp(6)) })
            wheels.addView(m, lp(dp(110), dp(230)))
            hp = h
            mp = m
            body.addView(wheels, lp(MATCH, WRAP).apply { topMargin = dp(16); bottomMargin = dp(16) })

            val c1 = card()
            c1.orientation = LinearLayout.VERTICAL
            val d = tv("", 15f)
            dateTv = d
            c1.addView(d, lp(MATCH, WRAP))
            val row = LinearLayout(this)
            row.orientation = LinearLayout.HORIZONTAL
            row.gravity = Gravity.CENTER
            val dayLabels = if (Lang.en(this)) arrayOf("M", "T", "W", "T", "F", "S", "S") else arrayOf("2", "3", "4", "5", "6", "7", "CN")
            for (i in 0..6) {
                val t = tv(dayLabels[i], 15f, if (i == 6) Col.RED else Col.TEXT, true)
                t.gravity = Gravity.CENTER
                t.setOnClickListener {
                    al.days = al.days xor (1 shl i)
                    paintDays()
                    updateDate()
                }
                dayViews.add(t)
                row.addView(t, lp(0, dp(38), 1f).apply { setMargins(dp(2), dp(10), dp(2), 0) })
            }
            c1.addView(row, lp(MATCH, WRAP))
            val e = EditText(this)
            e.hint = tr("Tên chuông báo", "Alarm name")
            e.setText(al.label)
            e.setSingleLine()
            name = e
            c1.addView(e, lp(MATCH, WRAP).apply { topMargin = dp(10) })
            body.addView(c1, lp(MATCH, WRAP).apply { bottomMargin = dp(12) })
        }

        val c2 = card()
        c2.orientation = LinearLayout.VERTICAL
        val sound = row(c2, tr("Âm thanh", "Sound"), true) { soundDialog() }
        soundSub = sound.first
        soundSw = sound.second!!
        soundSw.setOnCheckedChangeListener { _, on -> al.soundOn = on }
        val speak = row(c2, tr("Đọc giờ", "Read time aloud"), true) { speakSw.toggle() }
        speak.first.text = tr("Đọc thời gian hiện tại khi chuông vang lên", "Speak the current time when the alarm rings")
        speakSw = speak.second!!
        speakSw.setOnCheckedChangeListener { _, on -> al.speak = on }
        val vib = row(c2, tr("Rung", "Vibration"), true) { vibSw.toggle() }
        vib.first.text = tr("Rung khi chuông vang lên", "Vibrate when the alarm rings")
        vibSw = vib.second!!
        vibSw.setOnCheckedChangeListener { _, on -> al.vibrate = on }
        if (!isTimer) {
            val snz = row(c2, tr("Tạm dừng", "Snooze"), true) { snoozeDialog() }
            snzSub = snz.first
            snzSw = snz.second
            snz.second?.setOnCheckedChangeListener { _, on ->
                al.snoozeOn = on
                refreshRows()
            }
        }
        val typ = row(c2, tr("Gõ chữ để tắt", "Type to dismiss"), true) { typeSw.toggle() }
        typ.first.text = tr("Phải gõ đúng câu hiện trên màn hình mới tắt được chuông", "Type the phrase shown on screen to turn the alarm off")
        typeSw = typ.second!!
        typeSw.setOnCheckedChangeListener { _, on -> al.typeToStop = on }
        val bg = row(c2, tr("Nền chuông báo", "Alarm background"), false) { bgDialog() }
        bgSub = bg.first
        body.addView(c2, lp(MATCH, WRAP))

        body.addView(
            tv(tr("Muốn đọc giờ bằng tiếng Việt: vào Cài đặt > Ngôn ngữ > Đầu ra chuyển văn bản thành giọng nói, chọn Google và tải giọng Tiếng Việt.", "To read the time aloud, make sure a text-to-speech voice is installed (Settings > Language > Text-to-speech output)."), 13f, Col.SUB).apply {
                setPadding(dp(10), dp(14), dp(10), 0)
            }
        )

        val scroll = ScrollView(this)
        scroll.addView(body)
        root.addView(scroll, lp(MATCH, 0, 1f))

        val bar = LinearLayout(this)
        bar.orientation = LinearLayout.HORIZONTAL
        val quit = tv(tr("Thoát", "Cancel"), 18f, Col.TEXT, true).apply {
            gravity = Gravity.CENTER
            setOnClickListener { finish() }
        }
        val save = tv(tr("Lưu", "Save"), 18f, Col.TEXT, true).apply {
            gravity = Gravity.CENTER
            setOnClickListener { save() }
        }
        bar.addView(quit, lp(0, MATCH, 1f))
        bar.addView(save, lp(0, MATCH, 1f))
        root.addView(bar, lp(MATCH, dp(60)))
        setContentView(root)

        paintDays()
        updateDate()
        refreshRows()
    }

    private fun newAlarm(): Alarm {
        val c = Calendar.getInstance()
        val a = Store.defCfg(this).copy()
        a.id = 0
        a.hour = c.get(Calendar.HOUR_OF_DAY)
        a.minute = c.get(Calendar.MINUTE)
        a.days = 0
        a.label = ""
        a.enabled = true
        a.skip = 0L
        return a
    }

    private fun row(parent: LinearLayout, title: String, withSwitch: Boolean, onClick: () -> Unit): Pair<TextView, SwitchCompat?> {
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
        var sw: SwitchCompat? = null
        if (withSwitch) {
            val line = View(this)
            line.setBackgroundColor(0xFF3A3A3C.toInt())
            r.addView(line, lp(dp(1), dp(28)).apply { setMargins(dp(10), 0, dp(10), 0) })
            sw = makeSwitch()
            r.addView(sw)
        }
        col.setOnClickListener { onClick() }
        r.setOnClickListener { onClick() }
        parent.addView(r, lp(MATCH, WRAP))
        return Pair(sub, sw)
    }

    private fun paintDays() {
        dayViews.forEachIndexed { i, t ->
            val on = ((al.days shr i) and 1) == 1
            if (on) {
                t.background = roundBg(Col.ACCENT, dp(19).toFloat())
                t.setTextColor(Col.TEXT)
            } else {
                t.background = null
                t.setTextColor(if (i == 6) Col.RED else Col.TEXT)
            }
        }
    }

    private fun updateDate() {
        val d = dateTv ?: return
        if (al.days == 0) {
            val tmp = al.copy()
            tmp.hour = hp?.value ?: al.hour
            tmp.minute = mp?.value ?: al.minute
            val next = Scheduler.next(tmp)
            val c = Calendar.getInstance().apply { timeInMillis = next }
            val today = Calendar.getInstance()
            val day = if (c.get(Calendar.DAY_OF_YEAR) == today.get(Calendar.DAY_OF_YEAR)) tr("Hôm nay", "Today") else tr("Ngày mai", "Tomorrow")
            d.text = day + " - " + formatDate(c)
        } else if (al.days == 0x7F) {
            d.text = tr("Hằng ngày", "Every day")
        } else {
            val names = (0..6).filter { ((al.days shr it) and 1) == 1 }.map { dayShort(it) }
            d.text = tr("Hằng tuần: ", "Every week: ") + names.joinToString(", ")
        }
    }

    private fun refreshRows() {
        soundSub.text = soundName()
        soundSw.isChecked = al.soundOn
        speakSw.isChecked = al.speak
        vibSw.isChecked = al.vibrate
        typeSw.isChecked = al.typeToStop
        snzSw?.isChecked = al.snoozeOn
        snzSub?.text = if (al.snoozeOn) {
            al.snoozeMin.toString() + tr(" phút, ", " min, ") + (if (al.snoozeTimes <= 0) tr("Mãi mãi", "Forever") else al.snoozeTimes.toString() + tr(" lần", " times"))
        } else tr("Tắt", "Off")
        bgSub.text = if (al.bg.isBlank()) tr("Mặc định", "Default") else tr("Ảnh đã chọn", "Custom image")
    }

    private fun soundName(): String {
        if (al.sound.isBlank()) return tr("Mặc định", "Default")
        val uri = Uri.parse(al.sound)
        try {
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val n = c.getString(0)
                    if (!n.isNullOrBlank()) return n
                }
            }
        } catch (e: Exception) {
        }
        return try {
            RingtoneManager.getRingtone(this, uri)?.getTitle(this) ?: tr("Đã chọn", "Selected")
        } catch (e: Exception) {
            tr("Đã chọn", "Selected")
        }
    }

    private fun persist(u: Uri) {
        try {
            contentResolver.takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } catch (e: Exception) {
        }
    }

    private fun soundDialog() {
        val items = arrayOf(tr("Nhạc chuông có sẵn", "Built-in ringtones"), tr("Chọn bài nhạc trong máy", "Pick a song from phone"), tr("Mặc định", "Default"))
        AlertDialog.Builder(this)
            .setTitle(tr("Âm thanh", "Sound"))
            .setItems(items) { _, w ->
                when (w) {
                    0 -> {
                        val i = Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
                            .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM or RingtoneManager.TYPE_RINGTONE)
                            .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                            .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                            .putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, tr("Âm thanh chuông báo", "Alarm sound"))
                        if (al.sound.isNotBlank()) i.putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, Uri.parse(al.sound))
                        try {
                            pickRingtone.launch(i)
                        } catch (e: Exception) {
                            toast(tr("Máy không mở được danh sách nhạc chuông", "Could not open ringtone list"))
                        }
                    }
                    1 -> try {
                        pickAudio.launch(arrayOf("audio/*"))
                    } catch (e: Exception) {
                        toast(tr("Không mở được trình chọn tệp", "Could not open file picker"))
                    }
                    else -> {
                        al.sound = ""
                        al.soundOn = true
                        refreshRows()
                    }
                }
            }
            .show()
    }

    private fun bgDialog() {
        AlertDialog.Builder(this)
            .setTitle(tr("Nền chuông báo", "Alarm background"))
            .setItems(arrayOf(tr("Chọn ảnh", "Choose image"), tr("Mặc định (nền đen)", "Default (black)"))) { _, w ->
                if (w == 0) {
                    try {
                        pickImage.launch(arrayOf("image/*"))
                    } catch (e: Exception) {
                        toast(tr("Không mở được trình chọn ảnh", "Could not open image picker"))
                    }
                } else {
                    al.bg = ""
                    refreshRows()
                }
            }
            .show()
    }

    private fun snoozeDialog() {
        val mins = listOf(5, 10, 15, 30)
        val times = listOf(3, 5, 0)
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(dp(22), dp(10), dp(22), 0)
        box.addView(tv(tr("Khoảng thời gian", "Interval"), 14f, Col.SUB))
        val g1 = RadioGroup(this)
        mins.forEachIndexed { i, m ->
            val rb = RadioButton(this)
            rb.id = 100 + i
            rb.text = m.toString() + tr(" phút", " minutes")
            g1.addView(rb)
            if (al.snoozeMin == m) g1.check(rb.id)
        }
        box.addView(g1)
        box.addView(tv(tr("Lặp lại", "Repeat"), 14f, Col.SUB).apply { setPadding(0, dp(12), 0, 0) })
        val g2 = RadioGroup(this)
        times.forEachIndexed { i, t ->
            val rb = RadioButton(this)
            rb.id = 200 + i
            rb.text = if (t == 0) tr("Mãi mãi", "Forever") else t.toString() + tr(" lần", " times")
            g2.addView(rb)
            if ((if (al.snoozeTimes <= 0) 0 else al.snoozeTimes) == t) g2.check(rb.id)
        }
        box.addView(g2)
        val sc = ScrollView(this)
        sc.addView(box)
        AlertDialog.Builder(this)
            .setTitle(tr("Tạm dừng", "Snooze"))
            .setView(sc)
            .setNegativeButton(tr("Hủy", "Cancel"), null)
            .setPositiveButton(tr("Xong", "Done")) { _, _ ->
                mins.getOrNull(g1.checkedRadioButtonId - 100)?.let { al.snoozeMin = it }
                times.getOrNull(g2.checkedRadioButtonId - 200)?.let { al.snoozeTimes = it }
                al.snoozeOn = true
                refreshRows()
            }
            .show()
    }

    private fun save() {
        if (isDefaults) {
            Store.saveDefCfg(this, al)
            toast(tr("Đã lưu mặc định", "Defaults saved"))
            finish()
            return
        }
        if (isTimer) {
            Store.saveTimerCfg(this, al)
            toast(tr("Đã lưu âm thanh đếm giờ", "Timer sound saved"))
            finish()
            return
        }
        al.hour = hp?.value ?: al.hour
        al.minute = mp?.value ?: al.minute
        al.label = name?.text?.toString()?.trim() ?: ""
        al.enabled = true
        al.skip = 0L
        if (al.id == 0) al.id = Store.nextId(this)
        Store.upsert(this, al)
        Store.putL(this, "snz_" + al.id, 0L)
        Scheduler.schedule(this, al)
        toast(untilText(Scheduler.next(al)))
        finish()
    }
}
