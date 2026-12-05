package com.codewall
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.WallpaperManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * После перезагрузки Android сам запускает установленные живые обои. Приёмник «прогревает» сохранённую сцену,
 * а если обои были включены в приложении, но система их сбросила, присылает уведомление «вернуть».
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, i: Intent) {
        if (i.action != Intent.ACTION_BOOT_COMPLETED) return
        val pr = goAsync()
        Thread {
            try {
                val p = Prefs(ctx)
                Presets.maybeSwitch(ctx, p)
                p.stamp = System.currentTimeMillis()
                if (p.wpEnabled) {
                    Thread.sleep(8000)
                    val active = try { WallpaperManager.getInstance(ctx).wallpaperInfo?.packageName == ctx.packageName } catch (e: Exception) { false }
                    if (!active) notifyReset(ctx)
                }
            } catch (e: Throwable) { CrashLog.add(ctx, "BootReceiver", e) }
            pr.finish()
        }.start()
    }

    private fun notifyReset(ctx: Context) {
        try {
            val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(NotificationChannel("wp_reset", "Напоминания об обоях", NotificationManager.IMPORTANCE_DEFAULT))
            val pi = PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val n = Notification.Builder(ctx, "wp_reset")
                .setSmallIcon(android.R.drawable.stat_notify_more)
                .setContentTitle("Живые обои сбросились")
                .setContentText("Нажми, чтобы вернуть PoiPaper")
                .setContentIntent(pi).setAutoCancel(true).build()
            nm.notify(7, n)
        } catch (e: Throwable) { CrashLog.add(ctx, "Уведомление об обоях", e) }
    }
}
