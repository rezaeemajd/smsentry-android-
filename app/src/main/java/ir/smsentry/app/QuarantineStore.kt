package ir.smsentry.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class QuarantinedSms(
    val id: String,
    val sender: String,
    val body: String,
    val receivedAt: Long,
    val reason: String
)

/** Keeps filtered SMS locally for recovery; does not upload message content. */
object QuarantineStore {
    private const val PREFS = "smsentry"
    private const val KEY = "quarantine_json"
    private const val MAX_ITEMS = 100

    fun add(context: Context, sender: String, body: String, receivedAt: Long, reason: String) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val current = runCatching { JSONArray(prefs.getString(KEY, "[]")) }.getOrDefault(JSONArray())
        val entry = JSONObject()
            .put("id", "${receivedAt}_${sender.hashCode()}_${body.hashCode()}")
            .put("sender", sender)
            .put("body", body)
            .put("receivedAt", receivedAt)
            .put("reason", reason)
        val next = JSONArray().put(entry)
        for (index in 0 until minOf(current.length(), MAX_ITEMS - 1)) {
            next.put(current.getJSONObject(index))
        }
        prefs.edit().putString(KEY, next.toString()).apply()
    }

    fun list(context: Context): List<QuarantinedSms> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "[]")
        val array = runCatching { JSONArray(raw) }.getOrDefault(JSONArray())
        return buildList {
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                add(
                    QuarantinedSms(
                        id = item.optString("id"),
                        sender = item.optString("sender"),
                        body = item.optString("body"),
                        receivedAt = item.optLong("receivedAt"),
                        reason = item.optString("reason")
                    )
                )
            }
        }
    }

    fun remove(context: Context, id: String) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val current = runCatching { JSONArray(prefs.getString(KEY, "[]")) }.getOrDefault(JSONArray())
        val next = JSONArray()
        for (index in 0 until current.length()) {
            val item = current.optJSONObject(index) ?: continue
            if (item.optString("id") != id) next.put(item)
        }
        prefs.edit().putString(KEY, next.toString()).apply()
    }
}
