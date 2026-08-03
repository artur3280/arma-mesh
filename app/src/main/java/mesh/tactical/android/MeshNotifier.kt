package mesh.tactical.android

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat

private const val NOTIFICATION_CHANNEL_MESSAGES = "mesh_messages_v1"
private const val NOTIFICATION_CHANNEL_ALERTS = "mesh_alerts_v1"
private const val NOTIFICATION_ID_MESSAGE_BASE = 20_000
private const val NOTIFICATION_ID_ALERT_BASE = 30_000

class MeshNotifier(private val context: Context) {
    private val appContext = context.applicationContext
    private val manager = appContext.getSystemService(NotificationManager::class.java)

    fun ensureChannels() {
        val messageChannel = NotificationChannel(
            NOTIFICATION_CHANNEL_MESSAGES,
            appContext.getString(R.string.notification_channel_messages),
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = appContext.getString(R.string.notification_channel_messages_desc)
            lockscreenVisibility = Notification.VISIBILITY_PRIVATE
        }
        val alertChannel = NotificationChannel(
            NOTIFICATION_CHANNEL_ALERTS,
            appContext.getString(R.string.notification_channel_alerts),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = appContext.getString(R.string.notification_channel_alerts_desc)
            lockscreenVisibility = Notification.VISIBILITY_PRIVATE
            enableVibration(true)
            setSound(null, null)
        }
        manager.createNotificationChannels(listOf(messageChannel, alertChannel))
    }

    fun notifyMessage(senderCallsign: String, body: String, hasAttachment: Boolean) {
        if (!canNotify()) return
        val title = appContext.getString(R.string.notification_message_title, senderCallsign)
        val text = if (hasAttachment) {
            appContext.getString(R.string.notification_message_media)
        } else {
            body.take(96).ifBlank { appContext.getString(R.string.notification_message_generic) }
        }
        manager.notify(
            NOTIFICATION_ID_MESSAGE_BASE + stableNotificationSuffix(senderCallsign),
            buildNotification(NOTIFICATION_CHANNEL_MESSAGES, title, text, Notification.CATEGORY_MESSAGE),
        )
    }

    fun notifyAlert(alert: IncomingAlert) {
        if (!canNotify()) return
        val title = appContext.getString(R.string.notification_alert_title, alert.title)
        val text = appContext.getString(R.string.notification_alert_from, alert.senderCallsign)
        manager.notify(
            NOTIFICATION_ID_ALERT_BASE + stableNotificationSuffix(alert.alertId),
            buildNotification(NOTIFICATION_CHANNEL_ALERTS, title, text, Notification.CATEGORY_ALARM),
        )
    }

    private fun buildNotification(
        channelId: String,
        title: String,
        text: String,
        category: String,
    ): Notification {
        val publicVersion = Notification.Builder(appContext, channelId)
            .setSmallIcon(R.drawable.ic_launcher)
            .setContentTitle(appContext.getString(R.string.app_name))
            .setContentText(appContext.getString(R.string.notification_public_text))
            .setLocalOnly(true)
            .build()
        return Notification.Builder(appContext, channelId)
            .setSmallIcon(R.drawable.ic_launcher)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setCategory(category)
            .setContentIntent(openAppIntent())
            .setAutoCancel(true)
            .setLocalOnly(true)
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .setPublicVersion(publicVersion)
            .build()
    }

    private fun openAppIntent(): PendingIntent {
        val intent = Intent(appContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        return PendingIntent.getActivity(
            appContext,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun canNotify(): Boolean {
        ensureChannels()
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(appContext, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    }
}

private fun stableNotificationSuffix(value: String): Int =
    value.fold(0) { acc, char -> (acc * 31 + char.code) and 0x0FFF }
