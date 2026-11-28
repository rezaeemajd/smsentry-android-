package ir.smsentry.app

import android.content.ContentValues
import android.content.Context
import android.provider.Telephony

data class InboxSms(
    val id: Long,
    val sender: String,
    val body: String,
    val receivedAt: Long,
    val read: Boolean
)

object SmsInboxRepository {
    fun insert(context: Context, sender: String, body: String, receivedAt: Long): Boolean {
        if (Telephony.Sms.getDefaultSmsPackage(context) != context.packageName) return false
        return try {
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
            }
            context.contentResolver.insert(Telephony.Sms.Inbox.CONTENT_URI, values) != null
        } catch (_: Exception) {
            false
        }
    }

    fun latest(context: Context, limit: Int = 50): List<InboxSms> {
        return try {
            val projection = arrayOf(
                Telephony.Sms._ID,
                Telephony.Sms.ADDRESS,
                Telephony.Sms.BODY,
                Telephony.Sms.DATE,
                Telephony.Sms.READ
            )
            val cursor = context.contentResolver.query(
                Telephony.Sms.CONTENT_URI,
                projection,
                "${Telephony.Sms.TYPE}=?",
                arrayOf(Telephony.Sms.MESSAGE_TYPE_INBOX.toString()),
                "${Telephony.Sms.DATE} DESC LIMIT ${limit.coerceIn(1, 100)}"
            ) ?: return emptyList()
            cursor.use {
                buildList {
                    while (it.moveToNext()) {
                        add(
                            InboxSms(
                                id = it.getLong(0),
                                sender = it.getString(1).orEmpty(),
                                body = it.getString(2).orEmpty(),
                                receivedAt = it.getLong(3),
                                read = it.getInt(4) != 0
                            )
                        )
                    }
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }
}
