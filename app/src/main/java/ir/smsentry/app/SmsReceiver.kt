package ir.smsentry.app

import android.content.BroadcastReceiver
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.app.PendingIntent
import android.content.ClipboardManager
import android.content.ClipData
import android.os.Build
import android.provider.Telephony
import android.telephony.SmsMessage
import android.widget.Toast

class SmsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val isDeliver = action == Telephony.Sms.Intents.SMS_DELIVER_ACTION
        val isReceived = action == Telephony.Sms.Intents.SMS_RECEIVED_ACTION
        if (!isDeliver && !isReceived) return

        val isDefaultSmsApp = Telephony.Sms.getDefaultSmsPackage(context) == context.packageName
        // The default app receives SMS_DELIVER and may also receive SMS_RECEIVED.
        // Process the delivered copy only to avoid duplicate inserts and OTP copies.
        if (isReceived && isDefaultSmsApp) return
        if (isDeliver && !isDefaultSmsApp) return

        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent)
        if (messages.isNullOrEmpty()) return
        val body = messages.joinToString(separator = "") { it.messageBody.orEmpty() }
        val sender = messages.firstNotNullOfOrNull { it.originatingAddress } ?: "unknown"
        val receivedAt = messages.firstOrNull()?.timestampMillis ?: System.currentTimeMillis()

        val classification = SmsRuleEngine.classify(sender, body, SmsRuleStore.rules(context))

        if (isDeliver) {
            if (classification.decision == MessageDecision.BLOCK) {
                QuarantineStore.add(context, sender, body, receivedAt, classification.reason)
                return
            }
            try {
                val threadId = Telephony.Threads.getOrCreateThreadId(context, sender)
                val values = ContentValues().apply {
                    put(Telephony.Sms.ADDRESS, sender)
                    put(Telephony.Sms.BODY, body)
                    put(Telephony.Sms.DATE, receivedAt)
                    put(Telephony.Sms.DATE_SENT, receivedAt)
                    put(Telephony.Sms.READ, 0)
                    put(Telephony.Sms.SEEN, 0)
                    put(Telephony.Sms.TYPE, Telephony.Sms.MESSAGE_TYPE_INBOX)
                    put(Telephony.Sms.THREAD_ID, threadId)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP_MR1) {
                        put(Telephony.Sms.SUBSCRIPTION_ID, messages.firstOrNull()?.subscriptionId ?: -1)
                    }
                }
                context.contentResolver.insert(Telephony.Sms.Inbox.CONTENT_URI, values)
            } catch (error: Exception) {
                // Preserve the SMS for recovery if the provider write fails.
                QuarantineStore.add(
                    context, sender, body, receivedAt,
                    "ذخیره در صندوق پیامک ناموفق بود: ${error.javaClass.simpleName}"
                )
            }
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
        Toast.makeText(context, "کد یکبارمصرف کپی شد", Toast.LENGTH_SHORT).show()
    }
}
