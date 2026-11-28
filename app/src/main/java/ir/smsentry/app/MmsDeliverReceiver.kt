package ir.smsentry.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.widget.Toast

/**
 * Registered to satisfy the SMS/MMS handler contract. MMS decoding, retrieval,
 * persistence and conversation display are still a planned feature.
 */
class MmsDeliverReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Toast.makeText(
            context,
            "پشتیبانی پیام چندرسانه‌ای (MMS) هنوز تکمیل نشده است.",
            Toast.LENGTH_LONG
        ).show()
    }
}
