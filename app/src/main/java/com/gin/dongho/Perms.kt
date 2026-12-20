package com.gin.dongho

import android.app.NotificationManager
import android.app.AlarmManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings

fun Context.pkgUri(): Uri = Uri.parse("package:$packageName")

fun Context.details() = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkgUri())

fun Context.openFirst(vararg intents: Intent) {
    for (i in intents) {
        try {
            startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        } catch (e: Exception) {
        }
    }
    toast(tr("Không mở được. Vào Cài đặt > Ứng dụng > Đồng hồ để chỉnh.", "Could not open. Go to Settings > Apps > Clock."))
}

fun Context.openAutostart() {
    openFirst(
        Intent().setComponent(
            ComponentName(
                "com.miui.securitycenter",
                "com.miui.permcenter.autostart.AutoStartManagementActivity"
            )
        ),
        details()
    )
}

fun Context.openBattery() {
    openFirst(
        Intent().setComponent(
            ComponentName(
                "com.miui.powerkeeper",
                "com.miui.powerkeeper.ui.HiddenAppsConfigActivity"
            )
        ).putExtra("package_name", packageName).putExtra("package_label", tr("Đồng hồ", "Clock")),
        Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, pkgUri()),
        details()
    )
}

fun Context.openMiuiPerms() {
    openFirst(
        Intent("miui.intent.action.APP_PERM_EDITOR")
            .setClassName(
                "com.miui.securitycenter",
                "com.miui.permcenter.permissions.PermissionsEditorActivity"
            )
            .putExtra("extra_pkgname", packageName),
        details()
    )
}


fun Context.openExactAlarm() {
    if (Build.VERSION.SDK_INT >= 31) openFirst(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, pkgUri()), details())
}

fun Context.openFullScreen() {
    if (Build.VERSION.SDK_INT >= 34) openFirst(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, pkgUri()), details())
}

fun Context.openNotifSettings() {
    openFirst(
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName),
        details()
    )
}

object Perms {
    fun notif(c: Context) = c.getSystemService(NotificationManager::class.java).areNotificationsEnabled()
    fun exact(c: Context) = Build.VERSION.SDK_INT < 31 || c.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
    fun battery(c: Context) = c.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(c.packageName)
    fun fullScreen(c: Context) = Build.VERSION.SDK_INT < 34 || c.getSystemService(NotificationManager::class.java).canUseFullScreenIntent()
}
