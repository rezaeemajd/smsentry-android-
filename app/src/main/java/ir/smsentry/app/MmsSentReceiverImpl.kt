package ir.smsentry.app

import android.app.Activity
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Telephony
import com.klinker.android.send_message.MmsSentReceiver
import java.io.File

/**
 * Handles the platform MMS send callback.
 *
 * The upstream receiver unconditionally marks every callback as SENT, even when
 * Android reports an MMS error. This implementation preserves the actual result.
 */
class MmsSentReceiverImpl : MmsSentReceiver() {
    override fun updateInInternalDatabase(context: Context, intent: Intent, resultCode: Int) {
        val rawUri = intent.getStringExtra(MmsSentReceiver.EXTRA_CONTENT_URI).orEmpty()
        val messageUri = runCatching { Uri.parse(rawUri) }.getOrNull()
        if (messageUri != null &&
            messageUri.scheme == "content" &&
            messageUri.authority == Telephony.Mms.CONTENT_URI.authority
        ) {
            val messageBox = if (resultCode == Activity.RESULT_OK) {
                Telephony.Mms.MESSAGE_BOX_SENT
            } else {
                // Telephony provider's MESSAGE_BOX_FAILED value.
                5
            }
            runCatching {
                context.contentResolver.update(
                    messageUri,
                    ContentValues().apply {
                        put(Telephony.Mms.MESSAGE_BOX, messageBox)
                    },
                    null,
                    null
                )
            }.onFailure {
                android.util.Log.e("SMSentry-MMS", "Could not update MMS send state", it)
            }
        }

        // Keep deletion constrained to this app's cache directory.
        val rawPath = intent.getStringExtra(MmsSentReceiver.EXTRA_FILE_PATH).orEmpty()
        if (rawPath.isNotBlank()) {
            runCatching {
                val cache = context.cacheDir.canonicalFile
                val candidate = File(rawPath).canonicalFile
                if (candidate.parentFile == cache && candidate.name.startsWith("send.")) {
                    candidate.delete()
                }
            }
        }
        context.contentResolver.notifyChange(Telephony.Mms.CONTENT_URI, null)
    }

    override fun onMessageStatusUpdated(context: Context, intent: Intent, resultCode: Int) {
        android.util.Log.i(
            "SMSentry-MMS",
            if (resultCode == Activity.RESULT_OK) "MMS send accepted by platform" else "MMS send failed; resultCode=$resultCode"
        )
    }
}
