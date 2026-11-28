package ir.smsentry.app

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.provider.Telephony

data class MmsMediaPart(
    val uri: android.net.Uri,
    val mimeType: String,
    val name: String
)

data class InboxSms(
    val id: Long,
    val sender: String,
    val body: String,
    val receivedAt: Long,
    val read: Boolean,
    val threadId: Long = 0L,
    val type: Int = Telephony.Sms.MESSAGE_TYPE_INBOX,
    val isMms: Boolean = false,
    val hasAttachments: Boolean = false,
    val mediaParts: List<MmsMediaPart> = emptyList()
)

object SmsInboxRepository {
    private val projection = arrayOf(
        Telephony.Sms._ID,
        Telephony.Sms.ADDRESS,
        Telephony.Sms.BODY,
        Telephony.Sms.DATE,
        Telephony.Sms.READ,
        Telephony.Sms.THREAD_ID,
        Telephony.Sms.TYPE
    )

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

    fun insertSent(context: Context, recipients: List<String>, body: String, sentAt: Long): Boolean {
        if (Telephony.Sms.getDefaultSmsPackage(context) != context.packageName) return false
        return try {
            val address = recipients.joinToString(";")
            val threadId = Telephony.Threads.getOrCreateThreadId(context, recipients.toSet())
            val values = ContentValues().apply {
                put(Telephony.Sms.ADDRESS, address)
                put(Telephony.Sms.BODY, body)
                put(Telephony.Sms.DATE, sentAt)
                put(Telephony.Sms.DATE_SENT, sentAt)
                put(Telephony.Sms.READ, 1)
                put(Telephony.Sms.SEEN, 1)
                put(Telephony.Sms.TYPE, Telephony.Sms.MESSAGE_TYPE_SENT)
                put(Telephony.Sms.THREAD_ID, threadId)
            }
            context.contentResolver.insert(Telephony.Sms.CONTENT_URI, values) != null
        } catch (_: Exception) {
            false
        }
    }

    /** Main inbox timeline: incoming and outgoing SMS grouped into provider threads. */
    fun latest(context: Context, limit: Int = 5000): List<InboxSms> {
        val visibleTypes = listOf(
            Telephony.Sms.MESSAGE_TYPE_INBOX,
            Telephony.Sms.MESSAGE_TYPE_SENT,
            Telephony.Sms.MESSAGE_TYPE_OUTBOX,
            Telephony.Sms.MESSAGE_TYPE_FAILED,
            Telephony.Sms.MESSAGE_TYPE_QUEUED
        ).joinToString(",")
        return (query(context, "${Telephony.Sms.TYPE} IN ($visibleTypes)", emptyArray(), limit) +
            queryMms(context, limit))
            .sortedByDescending { it.receivedAt }
    }

    /** Inbox-only query used by the re-filter operation; sent texts must never be quarantined. */
    fun latestInbox(context: Context, limit: Int = 5000): List<InboxSms> =
        query(context, "${Telephony.Sms.TYPE}=?", arrayOf(Telephony.Sms.MESSAGE_TYPE_INBOX.toString()), limit)
            .sortedByDescending { it.receivedAt }

    fun conversation(context: Context, threadId: Long, limit: Int = 300): List<InboxSms> {
        val types = listOf(
            Telephony.Sms.MESSAGE_TYPE_INBOX,
            Telephony.Sms.MESSAGE_TYPE_SENT,
            Telephony.Sms.MESSAGE_TYPE_OUTBOX,
            Telephony.Sms.MESSAGE_TYPE_FAILED,
            Telephony.Sms.MESSAGE_TYPE_QUEUED
        ).joinToString(",")
        return (query(
            context,
            "${Telephony.Sms.THREAD_ID}=? AND ${Telephony.Sms.TYPE} IN ($types)",
            arrayOf(threadId.toString()),
            limit
        ) + queryMms(context, limit, threadId)).sortedBy { it.receivedAt }
    }


    /**
     * Reads fully retrieved MMS messages from the platform provider. Notification-only
     * rows are excluded so an undownloaded MMS is not shown as complete.
     */
    private fun queryMms(context: Context, limit: Int, threadId: Long? = null): List<InboxSms> {
        return runCatching {
            val projection = arrayOf(
                Telephony.Mms._ID, Telephony.Mms.DATE, Telephony.Mms.THREAD_ID,
                Telephony.Mms.MESSAGE_BOX, Telephony.Mms.READ, Telephony.Mms.SUBJECT,
                Telephony.Mms.MESSAGE_TYPE
            )
            // 132 = incoming RetrieveConf, 128 = outgoing SendReq.
            // Keep outgoing MMS rows visible so sent/outbox/failed state is reflected in conversations.
            val selection = buildString {
                append("${Telephony.Mms.MESSAGE_TYPE} IN (?,?)")
                if (threadId != null) append(" AND ${Telephony.Mms.THREAD_ID}=?")
            }
            val args = if (threadId != null) arrayOf("132", "128", threadId.toString()) else arrayOf("132", "128")
            val result = mutableListOf<InboxSms>()
            context.contentResolver.query(
                Telephony.Mms.CONTENT_URI, projection, selection, args,
                "${Telephony.Mms.DATE} DESC"
            )?.use { cursor ->
                while (cursor.moveToNext() && result.size < limit.coerceIn(1, 5000)) {
                    val id = cursor.getLong(0)
                    val dateMillis = cursor.getLong(1) * 1000L
                    val thread = cursor.getLong(2)
                    val box = cursor.getInt(3)
                    val read = cursor.getInt(4) != 0
                    val subject = cursor.getString(5).orEmpty()
                    val sender = queryMmsSender(context, id, outgoing = box != 1)
                    val (text, mediaParts) = queryMmsParts(context, id)
                    val body = text.ifBlank {
                        subject.ifBlank { if (mediaParts.isNotEmpty()) "پیام چندرسانه‌ای" else "MMS" }
                    }
                    result += InboxSms(
                        id = -id, sender = sender, body = body, receivedAt = dateMillis,
                        read = read, threadId = thread,
                        type = when (box) {
                            2 -> Telephony.Sms.MESSAGE_TYPE_SENT
                            4 -> Telephony.Sms.MESSAGE_TYPE_OUTBOX
                            5 -> Telephony.Sms.MESSAGE_TYPE_FAILED
                            else -> Telephony.Sms.MESSAGE_TYPE_INBOX
                        },
                        isMms = true, hasAttachments = mediaParts.isNotEmpty(),
                        mediaParts = mediaParts
                    )
                }
            }
            result
        }.getOrDefault(emptyList())
    }

    private fun queryMmsSender(context: Context, messageId: Long, outgoing: Boolean): String {
        return runCatching {
            context.contentResolver.query(
                Telephony.Mms.CONTENT_URI.buildUpon().appendPath(messageId.toString()).appendPath("addr").build(),
                arrayOf(Telephony.Mms.Addr.ADDRESS),
                "${Telephony.Mms.Addr.MSG_ID}=? AND ${Telephony.Mms.Addr.TYPE}=?",
                arrayOf(messageId.toString(), if (outgoing) "151" else "137"), null
            )?.use { if (it.moveToFirst()) it.getString(0).orEmpty() else "" }.orEmpty()
        }.getOrDefault("")
    }

    private fun queryMmsParts(context: Context, messageId: Long): Pair<String, List<MmsMediaPart>> {
        return runCatching {
            val text = StringBuilder()
            val mediaParts = mutableListOf<MmsMediaPart>()
            context.contentResolver.query(
                Telephony.Mms.Part.CONTENT_URI,
                arrayOf(Telephony.Mms.Part._ID, Telephony.Mms.Part.CONTENT_TYPE, Telephony.Mms.Part.TEXT, Telephony.Mms.Part.NAME),
                "${Telephony.Mms.Part.MSG_ID}=?",
                arrayOf(messageId.toString()), null
            )?.use { cursor ->
                while (cursor.moveToNext()) {
                    val partId = cursor.getLong(0)
                    val contentType = cursor.getString(1).orEmpty().lowercase(java.util.Locale.ROOT)
                    if (contentType.startsWith("text/plain")) {
                        val partText = cursor.getString(2).orEmpty()
                        if (partText.isNotBlank()) {
                            if (text.isNotEmpty()) text.append("\\n")
                            text.append(partText)
                        }
                    } else if (contentType.isNotBlank() && contentType != "application/smil" &&
                        !contentType.startsWith("application/")) {
                        val name = cursor.getString(3).orEmpty().ifBlank {
                            when {
                                contentType.startsWith("image/") -> "تصویر"
                                contentType.startsWith("audio/") -> "صوت"
                                contentType.startsWith("video/") -> "ویدئو"
                                else -> "پیوست"
                            }
                        }
                        mediaParts += MmsMediaPart(
                            uri = ContentUris.withAppendedId(Telephony.Mms.Part.CONTENT_URI, partId),
                            mimeType = contentType,
                            name = name
                        )
                    }
                }
            }
            text.toString() to mediaParts
        }.getOrDefault("" to emptyList())
    }

    private fun query(context: Context, selection: String, args: Array<String>, limit: Int): List<InboxSms> {
        return try {
            val cursor = context.contentResolver.query(
                Telephony.Sms.CONTENT_URI, projection, selection, args, "${Telephony.Sms.DATE} DESC"
            ) ?: return emptyList()
            cursor.use {
                buildList {
                    while (it.moveToNext() && size < limit.coerceIn(1, 5000)) {
                        add(
                            InboxSms(
                                id = it.getLong(0),
                                sender = it.getString(1).orEmpty(),
                                body = it.getString(2).orEmpty(),
                                receivedAt = it.getLong(3),
                                read = it.getInt(4) != 0,
                                threadId = it.getLong(5),
                                type = it.getInt(6)
                            )
                        )
                    }
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    /**
     * Deletes only the explicitly selected SMS threads. The app must hold the default-SMS role.
     * IDs are bound as selection arguments; no user-provided SQL is interpolated.
     */
    fun deleteThreads(context: Context, threadIds: Set<Long>): Int {
        if (threadIds.isEmpty() || Telephony.Sms.getDefaultSmsPackage(context) != context.packageName) return 0
        val ids = threadIds.filter { it > 0L }.distinct()
        if (ids.isEmpty()) return 0
        val args = ids.map { it.toString() }.toTypedArray()
        val placeholders = ids.joinToString(",") { "?" }
        val smsDeleted = runCatching {
            context.contentResolver.delete(
                Telephony.Sms.CONTENT_URI,
                "${Telephony.Sms.THREAD_ID} IN ($placeholders)", args
            )
        }.getOrDefault(0)
        val mmsDeleted = runCatching {
            context.contentResolver.delete(
                Telephony.Mms.CONTENT_URI,
                "${Telephony.Mms.THREAD_ID} IN ($placeholders)", args
            )
        }.getOrDefault(0)
        return smsDeleted + mmsDeleted
    }

    /** Deletes only explicitly selected SMS rows, never the surrounding conversation. */
    fun deleteMessages(context: Context, messageIds: Set<Long>): Int {
        if (messageIds.isEmpty() || Telephony.Sms.getDefaultSmsPackage(context) != context.packageName) return 0
        var deleted = 0
        messageIds.distinct().forEach { id ->
            if (id == 0L) return@forEach
            val uri = if (id < 0L) ContentUris.withAppendedId(Telephony.Mms.CONTENT_URI, -id)
                else ContentUris.withAppendedId(Telephony.Sms.CONTENT_URI, id)
            val result = runCatching {
                context.contentResolver.delete(uri, null, null)
            }.getOrDefault(0)
            if (result > 0) deleted += result
        }
        return deleted
    }

    fun markThreadRead(context: Context, threadId: Long) {
        if (Telephony.Sms.getDefaultSmsPackage(context) != context.packageName) return
        runCatching {
            val values = ContentValues().apply {
                put(Telephony.Sms.READ, 1)
                put(Telephony.Sms.SEEN, 1)
            }
            context.contentResolver.update(
                Telephony.Sms.CONTENT_URI, values,
                "${Telephony.Sms.THREAD_ID}=? AND ${Telephony.Sms.TYPE}=?",
                arrayOf(threadId.toString(), Telephony.Sms.MESSAGE_TYPE_INBOX.toString())
            )
        }
    }

    /**
     * Re-evaluates existing inbox SMS against current rules.
     * Each message is first copied to local quarantine; only then is the inbox row removed.
     */
    fun reapplyRules(context: Context, limit: Int = 5000): ReapplyResult {
        if (Telephony.Sms.getDefaultSmsPackage(context) != context.packageName) {
            return ReapplyResult(0, 0, 0, "SMSentry باید برنامه پیامک پیش‌فرض باشد.")
        }
        var moved = 0
        var failed = 0
        var skipped = 0
        var available = QuarantineStore.remainingCapacity(context)
        val rules = SmsRuleStore.rules(context)
        val items = latestInbox(context, limit)
        for (sms in items) {
            val result = SmsRuleEngine.classify(sms.sender, sms.body, rules)
            if (result.decision != MessageDecision.BLOCK) continue
            if (available <= 0) {
                skipped++
                continue
            }
            if (!QuarantineStore.add(context, sms.sender, sms.body, sms.receivedAt, result.reason)) {
                skipped++
                available = 0
                continue
            }
            available--
            val deleted = runCatching {
                context.contentResolver.delete(
                    ContentUris.withAppendedId(Telephony.Sms.CONTENT_URI, sms.id), null, null
                ) > 0
            }.getOrDefault(false)
            if (deleted) moved++ else failed++
        }
        return ReapplyResult(moved, failed, skipped, "بررسی ${items.size} پیام انجام شد.")
    }
}

data class ReapplyResult(val movedToQuarantine: Int, val failed: Int, val skippedCapacity: Int, val message: String)
