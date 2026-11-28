package ir.smsentry.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.telephony.SmsMessage
import android.content.ClipboardManager
import android.content.ClipData
import android.widget.Toast

class SmsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != "android.provider.Telephony.SMS_RECEIVED") return
        val bundle = intent.extras ?: return
        val pdus = bundle.get("pdus") as? Array<*> ?: return
        val format = bundle.getString("format")
        val body = pdus.mapNotNull { pdu ->
            (pdu as? ByteArray)?.let { SmsMessage.createFromPdu(it, format)?.messageBody }
        }.joinToString("")
        val otp = OtpParser.extract(body) ?: return
        if (!context.getSharedPreferences("smsentry", Context.MODE_PRIVATE).getBoolean("auto_copy_otp", false)) return
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("OTP", otp))
        Toast.makeText(context, "کد یکبارمصرف کپی شد", Toast.LENGTH_SHORT).show()
    }
}
