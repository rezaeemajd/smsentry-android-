package ir.smsentry.app

import android.app.IntentService
import android.content.Intent
import android.os.Build
import android.telephony.SmsManager
import android.widget.Toast

@Suppress("DEPRECATION")
class RespondViaMessageService : IntentService("SMSentryRespondViaMessage") {
    override fun onHandleIntent(intent: Intent?) {
        val request = intent ?: return
        val destination = request.data?.schemeSpecificPart?.substringBefore('?').orEmpty()
        val text = request.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
        if (destination.isBlank() || text.isBlank()) return
        try {
            val manager = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                getSystemService(SmsManager::class.java)
            } else {
                SmsManager.getDefault()
            }
            val parts = manager.divideMessage(text)
            if (parts.size > 1) manager.sendMultipartTextMessage(destination, null, parts, null, null)
            else manager.sendTextMessage(destination, null, text, null, null)
        } catch (_: Exception) {
            // The service is invoked by the system; avoid leaking message text to logs.
        }
    }
}
