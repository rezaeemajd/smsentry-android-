package ir.smsentry.app

import android.content.Context

object SmsRuleStore {
    private const val PREFS = "smsentry"

    private fun values(context: Context, key: String): Set<String> =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getStringSet(key, emptySet())
            ?.toSet() ?: emptySet()

    fun rules(context: Context): SmsRuleSet = SmsRuleSet(
        blockedSenders = values(context, "blocked_senders"),
        allowedSenders = values(context, "allowed_senders"),
        blockedKeywords = values(context, "block_keywords"),
        allowedKeywords = values(context, "allow_keywords")
    )

    fun update(context: Context, key: String, items: Set<String>) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putStringSet(key, items.toSet()).apply()
    }
}
