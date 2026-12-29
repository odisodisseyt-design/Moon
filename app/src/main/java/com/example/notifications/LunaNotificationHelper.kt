package com.example.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R

object LunaNotificationHelper {
    const val CHANNEL_CYCLE = "luna_cycle_reminders"
    const val CHANNEL_UPDATES = "luna_app_updates"

    private const val ID_CYCLE_REMINDER = 1001
    private const val ID_PARTNER_PERIOD_ALERT = 1002
    private const val ID_UPDATE_AVAILABLE = 1003

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            val cycleChannel = NotificationChannel(
                CHANNEL_CYCLE,
                context.getString(R.string.notification_channel_cycle_name),
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = context.getString(R.string.notification_channel_cycle_desc)
            }
            val updatesChannel = NotificationChannel(
                CHANNEL_UPDATES,
                context.getString(R.string.notification_channel_updates_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = context.getString(R.string.notification_channel_updates_desc)
            }
            manager.createNotificationChannel(cycleChannel)
            manager.createNotificationChannel(updatesChannel)
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun showCycleReminder(context: Context, title: String, body: String) {
        showNotification(context, CHANNEL_CYCLE, ID_CYCLE_REMINDER, title, body)
    }

    fun showPartnerPeriodAlert(context: Context, ownerName: String) {
        val title = "$ownerName: начались месячные"
        val body = "Самое время проявить заботу и тепло. Откройте приложение, чтобы увидеть самочувствие."
        showNotification(context, CHANNEL_CYCLE, ID_PARTNER_PERIOD_ALERT, title, body)
    }

    fun showUpdateNotification(context: Context, versionTag: String) {
        val title = "Доступна новая версия Луны ($versionTag)"
        val body = "Откройте настройки приложения, чтобы перейти к релизу на GitHub."
        showNotification(context, CHANNEL_UPDATES, ID_UPDATE_AVAILABLE, title, body)
    }

    private fun showNotification(
        context: Context,
        channelId: String,
        notificationId: Int,
        title: String,
        body: String,
    ) {
        if (!hasNotificationPermission(context)) return
        ensureChannels(context)

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
        } catch (_: SecurityException) {
            // Разрешение может быть отозвано пользователем в настройках системы
        }
    }
}
