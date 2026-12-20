package com.gin.dongho

import android.Manifest
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat

class MainActivity : AppCompatActivity() {
    companion object {
        const val ACTION_REFRESH = "com.gin.dongho.REFRESH"
    }

    private lateinit var pages: List<Page>
    private val tabs = mutableListOf<TextView>()
    private var current = 0
    private val handler = Handler(Looper.getMainLooper())
    private val ticker = object : Runnable {
        override fun run() {
            pages[current].tick()
            handler.postDelayed(this, 40)
        }
    }
    private val refresher = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            pages.forEach { it.resume() }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setBackgroundColor(Col.BG)

        val container = FrameLayout(this)
        pages = listOf(AlarmPage(this), WorldPage(this), StopwatchPage(this), TimerPage(this))
        pages.forEach { container.addView(it.view, FrameLayout.LayoutParams(MATCH, MATCH)) }
        root.addView(container, lp(MATCH, 0, 1f))

        val bar = LinearLayout(this)
        bar.orientation = LinearLayout.HORIZONTAL
        bar.gravity = Gravity.CENTER_VERTICAL
        listOf("Chuông báo", "Đồng hồ TG", "Bấm giờ", "Đếm giờ").forEachIndexed { i, n ->
            val t = tv(n, 14f, Col.SUB)
            t.gravity = Gravity.CENTER
            t.setOnClickListener { select(i) }
            tabs.add(t)
            bar.addView(t, lp(0, MATCH, 1f))
        }
        root.addView(bar, lp(MATCH, dp(60)))
        setContentView(root)

        select(savedInstanceState?.getInt("tab") ?: 0)
        handleFocus(intent)

        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
        if (!Store.flag(this, "guide")) {
            Store.setFlag(this, "guide")
            setupGuide()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleFocus(intent)
    }

    private fun handleFocus(i: Intent?) {
        val id = i?.getIntExtra("focusId", 0) ?: 0
        if (id == 0) return
        i?.removeExtra("focusId")
        select(0)
        (pages[0] as? AlarmPage)?.focus(id)
    }

    fun select(i: Int) {
        current = i
        pages.forEachIndexed { k, p -> p.view.visibility = if (k == i) View.VISIBLE else View.GONE }
        tabs.forEachIndexed { k, t ->
            t.setTextColor(if (k == i) Col.TEXT else Col.SUB)
            t.paint.isFakeBoldText = k == i
            t.invalidate()
        }
        pages[i].resume()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt("tab", current)
    }

    override fun onResume() {
        super.onResume()
        ContextCompat.registerReceiver(
            this, refresher, IntentFilter(ACTION_REFRESH), ContextCompat.RECEIVER_NOT_EXPORTED
        )
        pages.forEach { it.resume() }
        handler.post(ticker)
        NextNotif.update(this)
    }

    override fun onPause() {
        super.onPause()
        try {
            unregisterReceiver(refresher)
        } catch (e: Exception) {
        }
        handler.removeCallbacks(ticker)
    }

    fun scaffold(header: View?, content: View, actions: List<Action>): LinearLayout {
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        val top = LinearLayout(this)
        top.orientation = LinearLayout.HORIZONTAL
        top.gravity = Gravity.END or Gravity.CENTER_VERTICAL
        top.setPadding(dp(8), dp(4), dp(8), 0)
        for (a in actions) {
            val b = tv(a.label, 26f)
            b.gravity = Gravity.CENTER
            b.setPadding(dp(14), dp(4), dp(14), dp(4))
            b.setOnClickListener { a.fn(it) }
            top.addView(b, lp(WRAP, MATCH))
        }
        col.addView(top, lp(MATCH, dp(56)))
        if (header != null) {
            val h = FrameLayout(this)
            h.addView(header, FrameLayout.LayoutParams(MATCH, WRAP, Gravity.CENTER))
            col.addView(h, lp(MATCH, dp(180)))
        }
        col.addView(content, lp(MATCH, 0, 1f))
        return col
    }

    fun showMenu(anchor: View) {
        val items = mutableListOf<Action>()
        val on = NextNotif.enabled(this)
        items.add(Action(if (on) "Tắt thanh thông báo cố định" else "Bật thanh thông báo cố định") {
            Store.setBool(this, "nextNotif", !on)
            NextNotif.update(this)
            toast(if (on) "Đã tắt thanh thông báo cố định" else "Đã bật thanh thông báo cố định")
        })
        items.add(Action("Hướng dẫn thiết lập") { setupGuide() })
        items.add(Action("Tự khởi động") { openAutostart() })
        items.add(Action("Pin: Không hạn chế") { openBattery() })
        items.add(Action("Quyền khác (màn hình khóa, cửa sổ bật lên)") { openMiuiPerms() })
        if (Build.VERSION.SDK_INT >= 31) {
            items.add(Action("Quyền báo thức chính xác") {
                open(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, pkgUri()), details())
            })
        }
        if (Build.VERSION.SDK_INT >= 34) {
            items.add(Action("Quyền báo thức toàn màn hình") {
                open(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, pkgUri()), details())
            })
        }
        items.add(Action("Thông tin ứng dụng") { open(details()) })
        val pm = PopupMenu(this, anchor)
        items.forEachIndexed { i, a -> pm.menu.add(0, i, i, a.label) }
        pm.setOnMenuItemClickListener {
            items[it.itemId].fn(anchor)
            true
        }
        pm.show()
    }

    private fun pkgUri(): Uri = Uri.parse("package:$packageName")

    private fun details() = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkgUri())

    private fun open(vararg intents: Intent) {
        for (i in intents) {
            try {
                startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return
            } catch (e: Exception) {
            }
        }
        toast("Không mở được. Vào Cài đặt > Ứng dụng > Đồng hồ để chỉnh.")
    }

    private fun openAutostart() {
        open(
            Intent().setComponent(
                ComponentName(
                    "com.miui.securitycenter",
                    "com.miui.permcenter.autostart.AutoStartManagementActivity"
                )
            ),
            details()
        )
    }

    private fun openBattery() {
        open(
            Intent().setComponent(
                ComponentName(
                    "com.miui.powerkeeper",
                    "com.miui.powerkeeper.ui.HiddenAppsConfigActivity"
                )
            ).putExtra("package_name", packageName).putExtra("package_label", "Đồng hồ"),
            Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, pkgUri()),
            details()
        )
    }

    private fun openMiuiPerms() {
        open(
            Intent("miui.intent.action.APP_PERM_EDITOR")
                .setClassName(
                    "com.miui.securitycenter",
                    "com.miui.permcenter.permissions.PermissionsEditorActivity"
                )
                .putExtra("extra_pkgname", packageName),
            details()
        )
    }

    private fun setupGuide() {
        AlertDialog.Builder(this)
            .setTitle("Thiết lập để báo thức kêu đúng giờ")
            .setMessage(
                "Nhiều máy Android hay tự tắt app chạy ngầm, nên bạn cần:\n\n" +
                    "1. Bật Tự khởi động cho app Đồng hồ.\n" +
                    "2. Đặt Pin thành Không hạn chế.\n" +
                    "3. Trong Quyền khác: cho phép Hiện trên màn hình khóa và Hiện cửa sổ bật lên khi chạy nền.\n" +
                    "4. Cho phép Thông báo.\n" +
                    "5. Muốn đọc giờ: cài giọng Tiếng Việt cho Google Text-to-Speech.\n\n" +
                    "Các mục này nằm trong nút ⋮ ở góc trên."
            )
            .setPositiveButton("Pin") { _, _ -> openBattery() }
            .setNeutralButton("Tự khởi động") { _, _ -> openAutostart() }
            .setNegativeButton("Để sau", null)
            .show()
    }
}
