package com.example.persianclock

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.IconCompat
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * اعلان دائمی تاریخ بدون Foreground Service.
 *
 * اعلان «ongoing» را سیستم نگه می‌دارد (نه پردازش برنامه)، پس با کشته شدن پردازش هم می‌ماند.
 * فقط در این زمان‌ها دوباره ساخته می‌شود: نیمه‌شب، تغییر تاریخ/ساعت/منطقه زمانی، بوت، آپدیت برنامه.
 * هیچ سرویس یا تایمر دائمی لازم نیست، پس نه احتمال کرش ناشی از محدودیت‌های سرویس پس‌زمینه
 * (اندروید ۱۲+ / HyperOS) هست و نه مصرف باتری.
 */
object NotificationController {
    const val CHANNEL_ID = "persian_date"
    const val NOTIF_ID = 1001
    const val ACTION_REPOST = "com.example.persianclock.REPOST"
    const val ACTION_MIDNIGHT = "com.example.persianclock.MIDNIGHT"

    fun openAppIntent(ctx: Context): PendingIntent = PendingIntent.getActivity(
        ctx, 1, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    fun hasPermission(ctx: Context): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun ensureChannel(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        val ch = NotificationChannel(CHANNEL_ID, "تاریخ شمسی", NotificationManager.IMPORTANCE_LOW).apply {
            description = "اعلان دائمی نمایش تاریخ شمسی"
            setShowBadge(false)
            setSound(null, null)
            enableVibration(false)
        }
        nm.createNotificationChannel(ch)
    }

    fun build(ctx: Context): Notification {
        val s = SettingsStore(ctx).load()
        val now = ZonedDateTime.now()
        val ld = now.toLocalDate()
        val jd = JalaliCalendar.fromLocalDate(ld)
        val icon = if (s.statusIcon) {
            IconCompat.createWithBitmap(WidgetRenderer.renderDayIcon(PersianFormat.digits(jd.day.toString())))
        } else {
            IconCompat.createWithResource(ctx, R.drawable.ic_stat_calendar)
        }
        return NotificationCompat.Builder(ctx, CHANNEL_ID)
            .setSmallIcon(icon)
            .setContentTitle(PersianFormat.date(jd, JalaliCalendar.weekdayName(ld), PersianFormat.FMT_FULL))
            .setContentText(PersianFormat.gregorian(now))
            .setOngoing(true)
            .setAutoCancel(false)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setShowWhen(false)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(openAppIntent(ctx))
            .setDeleteIntent(
                PendingIntent.getBroadcast(
                    ctx, 2, Intent(ctx, ClockReceiver::class.java).setAction(ACTION_REPOST),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            )
            .build()
    }

    private fun show(ctx: Context) {
        if (!hasPermission(ctx)) return
        try {
            ensureChannel(ctx)
            ctx.getSystemService(NotificationManager::class.java).notify(NOTIF_ID, build(ctx))
        } catch (e: Exception) {
            // برخی ROMها هنگام ارسال اعلان استثنا می‌دهند؛ نباید کل برنامه بیفتد
            Log.w("Rooznegar", "نمایش اعلان ممکن نشد", e)
        }
    }

    /** اعلان را مطابق تنظیمات نمایش یا حذف می‌کند و آلارم نیمه‌شب را تنظیم/لغو می‌کند. */
    fun sync(ctx: Context) {
        val app = ctx.applicationContext
        if (SettingsStore(app).load().notification && hasPermission(app)) {
            show(app)
            scheduleMidnight(app)
        } else {
            app.getSystemService(NotificationManager::class.java).cancel(NOTIF_ID)
            cancelMidnight(app)
        }
        WidgetUpdater.scheduleNext(app)
    }

    /** اگر کاربر اعلان را پاک کرد (مثلاً «پاک کردن همه»)، دوباره نمایش داده می‌شود. */
    fun repost(ctx: Context) {
        val app = ctx.applicationContext
        if (SettingsStore(app).load().notification) show(app)
    }

    private fun midnightIntent(app: Context): PendingIntent = PendingIntent.getBroadcast(
        app, 4, Intent(app, ClockReceiver::class.java).setAction(ACTION_MIDNIGHT),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    fun scheduleMidnight(app: Context) {
        val am = app.getSystemService(AlarmManager::class.java)
        val at = LocalDate.now().plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli() + 2000
        val pi = midnightIntent(app)
        try {
            if (WidgetUpdater.canScheduleExact(app)) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        } catch (e: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        }
    }

    private fun cancelMidnight(app: Context) {
        app.getSystemService(AlarmManager::class.java).cancel(midnightIntent(app))
    }
}
