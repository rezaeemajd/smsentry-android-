package ir.smsentry.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import android.telephony.SmsMessage
import android.content.ClipboardManager
import android.content.ClipData
import android.widget.Toast

class SmsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val isDeliver = action == Telephony.Sms.Intents.SMS_DELIVER_ACTION
        val isReceived = action == Telephony.Sms.Intents.SMS_RECEIVED_ACTION
        if (!isDeliver && !isReceived) return

        val isDefaultSmsApp = Telephony.Sms.getDefaultSmsPackage(context) == context.packageName
        // A default SMS app receives SMS_DELIVER for inbox processing. SMS_RECEIVED
        // is a non-abortable notification intended for other verification use cases.
        if (isReceived && isDefaultSmsApp) return
        if (isDeliver && !isDefaultSmsApp) return

        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent)
        if (messages.isNullOrEmpty()) return
        val body = messages.joinToString(separator = "") { it.messageBody.orEmpty() }
        val sender = messages.firstNotNullOfOrNull { it.originatingAddress } ?: "unknown"
        val receivedAt = messages.firstOrNull()?.timestampMillis ?: System.currentTimeMillis()

        val classification = SmsRuleEngine.classify(sender, body, SmsRuleStore.rules(context))
        if (isDeliver) {
            if (classification.decision == MessageDecision.BLOCK && QuarantineStore.hasCapacity(context)) {
                if (QuarantineStore.add(context, sender, body, receivedAt, classification.reason)) {
                    SmsNotificationHelper.showIncoming(context, sender, blocked = true)
                    return
                }
            }
            if (!SmsInboxRepository.insert(context, sender, body, receivedAt)) {
                val stored = QuarantineStore.add(
                    context, sender, body, receivedAt,
                    "ذخیره پیام در صندوق پیامک ناموفق بود؛ برای بازیابی بررسی کنید"
                )
                if (stored) SmsNotificationHelper.showIncoming(context, sender, blocked = true)
                return
            }
            SmsNotificationHelper.showIncoming(context, sender, blocked = false)
        }
        copyOtpIfEnabled(context, body)
    }

    private fun copyOtpIfEnabled(context: Context, body: String) {
        if (!context.getSharedPreferences("smsentry", Context.MODE_PRIVATE)
                .getBoolean("auto_copy_otp", false)
        ) return
        val otp = OtpParser.extract(body) ?: return
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("OTP", otp))
        val isPersian = context.getSharedPreferences("smsentry", Context.MODE_PRIVATE)
            .getString("ui_language", "fa") != "en"
        Toast.makeText(
            context,
            if (isPersian) "کد یکبارمصرف کپی شد" else "One-time code copied",
            Toast.LENGTH_SHORT
        ).show()
    }
}
