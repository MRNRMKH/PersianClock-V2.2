package com.example.persianclock

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private fun appDetails(ctx: Context) {
    ctx.startActivity(
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    )
}

fun openBattery(ctx: Context) {
    try {
        ctx.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: Exception) {
        try { appDetails(ctx) } catch (_: Exception) { Toast.makeText(ctx, "باز کردن تنظیمات ممکن نشد", Toast.LENGTH_SHORT).show() }
    }
}

/** صفحه‌ی Autostart شیائومی/POCO؛ اگر نبود تنظیمات عمومی برنامه. */
fun openAutostart(ctx: Context) {
    try {
        ctx.startActivity(
            Intent().setComponent(
                ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    } catch (e: Exception) {
        try { appDetails(ctx) } catch (_: Exception) { Toast.makeText(ctx, "باز کردن تنظیمات ممکن نشد", Toast.LENGTH_SHORT).show() }
    }
}

@Composable
fun DiagnosticsControls() {
    val ctx = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var showLog by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            "اگر برنامه ناگهان بسته شد، علت دقیق (کرش، کشته شدن توسط سیستم یا محدودیت حافظه) اینجا ثبت می‌شود.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        OutlinedButton(onClick = { showLog = true }, modifier = Modifier.fillMaxWidth()) { Text("نمایش گزارش علت بسته شدن") }
        OutlinedButton(onClick = { openBattery(ctx) }, modifier = Modifier.fillMaxWidth()) { Text("تنظیمات باتری (بدون محدودیت)") }
        OutlinedButton(onClick = { openAutostart(ctx) }, modifier = Modifier.fillMaxWidth()) { Text("اجرای خودکار / Autostart (شیائومی)") }
    }

    if (showLog) {
        val text = remember { CrashLog.report(ctx) }
        AlertDialog(
            onDismissRequest = { showLog = false },
            title = { Text("گزارش پایداری") },
            text = {
                Column(Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState())) {
                    Text(text, style = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 11.sp, textDirection = TextDirection.Ltr))
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    clipboard.setText(AnnotatedString(text))
                    Toast.makeText(ctx, "کپی شد", Toast.LENGTH_SHORT).show()
                }) { Text("کپی") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { CrashLog.clear(ctx); showLog = false }) { Text("پاک کردن") }
                    TextButton(onClick = { showLog = false }) { Text("بستن") }
                }
            }
        )
    }
}

/**
 * اگر سیستم (HyperOS با «پاک‌سازی» / کشیدن از لیست اخیر) برنامه را بسته باشد، اعلان و آلارم‌ها هم پاک می‌شوند.
 * این کارت فقط در این حالت و فقط وقتی اعلان یا ویجت فعال است نشان داده می‌شود.
 */
@Composable
fun CleanKillNotice() {
    val ctx = LocalContext.current
    val prefs = remember { ctx.getSharedPreferences("ui_flags", Context.MODE_PRIVATE) }
    val last = remember { CrashLog.lastCleanKill(ctx) }
    val relevant = remember { SettingsStore(ctx).load().notification || WidgetUpdater.hasWidgets(ctx) }
    var dismissed by remember { mutableStateOf(prefs.getLong("clean_dismissed", 0L)) }
    if (last == null || !relevant || last <= dismissed) return

    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("گوشی برنامه را بسته بود", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer)
            Text(
                "سیستم (پاک‌سازی یا کشیدن از لیست اخیر) روزنگار را بسته و اعلان و ویجت را متوقف کرده است. " +
                    "برای ماندن اعلان: برنامه را در لیست اخیر «قفل» کنید، Autostart را روشن کنید و باتری را روی «بدون محدودیت» بگذارید.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = { openAutostart(ctx) }) { Text("Autostart") }
                TextButton(onClick = { openBattery(ctx) }) { Text("باتری") }
                TextButton(onClick = { prefs.edit().putLong("clean_dismissed", last).apply(); dismissed = last }) { Text("متوجه شدم") }
            }
        }
    }
}
