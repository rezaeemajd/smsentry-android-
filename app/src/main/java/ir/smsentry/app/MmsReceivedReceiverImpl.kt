package ir.smsentry.app

import android.content.Context
import android.net.Uri
import android.provider.Telephony
import com.klinker.android.send_message.MmsReceivedReceiver

/**
 * Called after the MMS transaction library downloads and persists the PDU
 * into the platform Telephony MMS provider.
 */
class MmsReceivedReceiverImpl : MmsReceivedReceiver() {
    override fun onMessageReceived(context: Context, messageUri: Uri) {
        context.contentResolver.notifyChange(Telephony.Mms.CONTENT_URI, null)
        SmsNotificationHelper.showIncoming(context, "MMS", blocked = false, isMms = true)
    }

    override fun onError(context: Context, error: String) {
        android.util.Log.e("SMSentry-MMS", error)
    }
}
