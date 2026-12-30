package com.example.persianclock

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** آلارم دقیقه‌ای ویجت + رویدادهای سیستم (بوت، نیمه‌شب، تغییر ساعت/تاریخ/منطقه زمانی، آپدیت برنامه). */
class ClockReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action

        if (action == NotificationController.ACTION_REPOST) {
            NotificationController.repost(context)
            return
        }
        when (action) {
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED ->
                ReminderScheduler.rescheduleAll(context)
        }
        // اعلان تاریخ فقط با رویدادهای غیر دقیقه‌ای به‌روز می‌شود (نیازی به پردازش هر دقیقه نیست)
        if (action != WidgetUpdater.ACTION_TICK) NotificationController.sync(context)

        WidgetUpdater.updateAll(context)
        WidgetUpdater.scheduleNext(context)
    }
}
