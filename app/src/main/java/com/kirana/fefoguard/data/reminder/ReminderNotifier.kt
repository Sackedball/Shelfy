package com.kirana.fefoguard.data.reminder

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.kirana.fefoguard.R
import com.kirana.fefoguard.domain.usecase.NotificationSummary
import com.kirana.fefoguard.ui.util.AppLanguage

/** Builds and posts the daily reminder. Nothing is posted on a day with nothing to do. */
object ReminderNotifier {
    private const val CHANNEL_ID = "expiry_reminders"
    private const val NOTIFICATION_ID = 4102

    /** One line per kind of alert, worst first, in the phone's language. */
    fun lines(
        context: Context,
        summary: NotificationSummary,
    ): List<String> {
        val res = context.resources
        return buildList {
            if (summary.expiredCount > 0) add("${summary.expiredCount} " + res.getQuantityString(R.plurals.alert_expired, summary.expiredCount))
            if (summary.criticalCount > 0) add("${summary.criticalCount} " + res.getQuantityString(R.plurals.alert_urgent, summary.criticalCount))
            if (summary.lowStockCount > 0) add("${summary.lowStockCount} " + res.getQuantityString(R.plurals.alert_low_stock, summary.lowStockCount))
        }
    }

    /** True if a notification was posted. */
    fun post(
        base: Context,
        summary: NotificationSummary,
    ): Boolean {
        if (!summary.hasAlerts) return false
        // The text follows the language chosen inside the app (before Android 13 the system does not do that).
        val context = AppLanguage.wrap(base)
        val granted =
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        if (!granted || !NotificationManagerCompat.from(context).areNotificationsEnabled()) return false
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, context.getString(R.string.reminder_channel), NotificationManager.IMPORTANCE_DEFAULT),
        )
        val lines = lines(context, summary)
        val open =
            context.packageManager.getLaunchIntentForPackage(context.packageName)?.let {
                PendingIntent.getActivity(context, 0, it, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            }
        val notification =
            NotificationCompat
                .Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_reminder)
                .setContentTitle(context.getString(R.string.reminder_title))
                .setContentText(lines.joinToString(", "))
                .setStyle(NotificationCompat.BigTextStyle().bigText(lines.joinToString("\n")))
                .setContentIntent(open)
                .setAutoCancel(true)
                .build()
        manager.notify(NOTIFICATION_ID, notification)
        return true
    }
}
