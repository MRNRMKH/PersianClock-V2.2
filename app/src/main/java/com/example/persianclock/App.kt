package com.example.persianclock

import android.app.ActivityManager
import android.app.Application
import android.content.Context
import android.os.Build
import android.util.Log
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        CrashLog.install(this)
    }
}

/**
 * ثبت علت دقیق بسته شدن برنامه:
 * ۱) هر استثنای مدیریت‌نشده با کامل stack trace در یک فایل داخلی ذخیره می‌شود.
 * ۲) دلیل خروج پردازش‌ها از خود سیستم خوانده می‌شود (کرش، ANR، کمبود حافظه، محدودیت حافظه‌ی اندروید ۱۷،
 *    کشته شدن توسط سیستم/ROM و ...).
 */
object CrashLog {
    private const val FILE = "crash_log.txt"

    fun install(ctx: Context) {
        val app = ctx.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            try {
                append(app, "UNCAUGHT در thread «${t.name}»\n" + Log.getStackTraceString(e))
            } catch (_: Throwable) {
            }
            previous?.uncaughtException(t, e)
        }
    }

    private fun stamp(ms: Long = System.currentTimeMillis()): String =
        SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ROOT).format(Date(ms))

    private fun append(ctx: Context, text: String) {
        val f = File(ctx.filesDir, FILE)
        f.appendText("[${stamp()}] $text\n\n")
        if (f.length() > 60_000) f.writeText(f.readText().takeLast(40_000))
    }

    fun clear(ctx: Context) {
        File(ctx.filesDir, FILE).delete()
    }

    private fun reasonName(r: Int) = when (r) {
        0 -> "UNKNOWN"
        1 -> "EXIT_SELF"
        2 -> "SIGNALED (کشته شدن با سیگنال)"
        3 -> "LOW_MEMORY"
        4 -> "CRASH (استثنای Java/Kotlin)"
        5 -> "CRASH_NATIVE"
        6 -> "ANR"
        7 -> "INITIALIZATION_FAILURE"
        8 -> "PERMISSION_CHANGE"
        9 -> "EXCESSIVE_RESOURCE_USAGE"
        10 -> "USER_REQUESTED"
        11 -> "USER_STOPPED (Force stop / پاک‌سازی ROM)"
        12 -> "DEPENDENCY_DIED"
        13 -> "OTHER"
        14 -> "FREEZER"
        15 -> "PACKAGE_UPDATED"
        16 -> "PACKAGE_STATE_CHANGE"
        17 -> "MEMORY_LIMITER (محدودیت حافظه‌ی اندروید ۱۷)"
        else -> "کد $r"
    }

    private fun exitReasons(ctx: Context): String {
        if (Build.VERSION.SDK_INT < 30) return "(نیازمند اندروید ۱۱ به بالا)"
        return try {
            val list = ctx.getSystemService(ActivityManager::class.java)
                .getHistoricalProcessExitReasons(ctx.packageName, 0, 8)
            if (list.isEmpty()) "(موردی ثبت نشده)"
            else list.joinToString("\n") { r ->
                "${stamp(r.timestamp)} | ${reasonName(r.reason)} | process=${r.processName} | importance=${r.importance} | ${r.description ?: ""}"
            }
        } catch (e: Exception) {
            "(خواندن ممکن نشد: ${e.javaClass.simpleName})"
        }
    }

    /** زمان آخرین بسته شدن برنامه توسط «پاک‌سازی» سیستم (HyperOS/MIUI) در ۳ روز اخیر، یا null. */
    fun lastCleanKill(ctx: Context): Long? {
        if (Build.VERSION.SDK_INT < 30) return null
        return try {
            ctx.getSystemService(ActivityManager::class.java)
                .getHistoricalProcessExitReasons(ctx.packageName, 0, 8)
                .filter { (it.reason == 13 || it.reason == 11) && (it.description ?: "").contains("clean", ignoreCase = true) }
                .maxOfOrNull { it.timestamp }
                ?.takeIf { System.currentTimeMillis() - it < 3L * 24 * 3600 * 1000 }
        } catch (e: Exception) {
            null
        }
    }

    fun report(ctx: Context): String {
        val ver = try {
            ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName
        } catch (e: Exception) {
            "?"
        }
        val crash = try {
            File(ctx.filesDir, FILE).takeIf { it.exists() }?.readText().orEmpty()
        } catch (e: Exception) {
            ""
        }
        return buildString {
            appendLine("Rooznegar $ver | ${Build.MANUFACTURER} ${Build.MODEL} | Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
            appendLine("اجازه اعلان: ${NotificationController.hasPermission(ctx)} | آلارم دقیق: ${WidgetUpdater.canScheduleExact(ctx)}")
            appendLine()
            appendLine("== دلیل بسته شدن پردازش‌ها (از سیستم) ==")
            appendLine(exitReasons(ctx))
            appendLine()
            appendLine("== استثناهای ثبت‌شده توسط برنامه ==")
            appendLine(if (crash.isBlank()) "(هیچ کرشی ثبت نشده)" else crash)
        }
    }
}
