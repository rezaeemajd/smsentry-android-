package ir.smsentry.app

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat

object SmsNotificationHelper {
    private const val CHANNEL_ID = "smsentry_incoming_sms"

    fun showIncoming(context: Context, sender: String, blocked: Boolean, isMms: Boolean = false) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "SMSentry messages",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Notifications for newly received SMS messages"
                lockscreenVisibility = android.app.Notification.VISIBILITY_PRIVATE
            }
            manager.createNotificationChannel(channel)
        }

        val openApp = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pending = PendingIntent.getActivity(
            context,
            500,
            openApp,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val isPersian = context.getSharedPreferences("smsentry", Context.MODE_PRIVATE)
            .getString("ui_language", "fa") != "en"
        val title = sender.ifBlank { "SMS" }
        val content = if (isPersian) {
            if (blocked) "پیام در قرنطینه قرار گرفت" else if (isMms) "پیام چندرسانه‌ای جدید دریافت شد" else "پیامک جدید دریافت شد"
        } else {
            if (blocked) "Message moved to quarantine" else if (isMms) "New MMS received" else "New SMS received"
        }
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.sym_action_email)
            .setContentTitle(title)
            .setContentText(content)
            .setStyle(NotificationCompat.BigTextStyle().bigText(content))
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setAutoCancel(true)
            .setContentIntent(pending)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify((System.currentTimeMillis() % Int.MAX_VALUE).toInt(), notification)
        }
    }
}
