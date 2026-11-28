package ir.smsentry.app

object OtpParser {
    private val digits = mapOf(
        '۰' to '0', '۱' to '1', '۲' to '2', '۳' to '3', '۴' to '4',
        '۵' to '5', '۶' to '6', '۷' to '7', '۸' to '8', '۹' to '9',
        '٠' to '0', '١' to '1', '٢' to '2', '٣' to '3', '٤' to '4',
        '٥' to '5', '٦' to '6', '٧' to '7', '٨' to '8', '٩' to '9'
    )

    fun normalize(text: String): String = buildString(text.length) {
        text.forEach { ch ->
            when (ch) {
                'ي' -> append('ی')
                'ك' -> append('ک')
                in '\u064b'..'\u065f', '\u0670', '\u200c', '\u200f', '\ufeff' -> Unit
                else -> append(digits[ch] ?: ch)
            }
        }
    }

    fun extract(text: String): String? {
        val normalized = normalize(text)
        val context = Regex("(?i)(کد|code|رمز|otp|verification|تایید|تأیید|ورود)").containsMatchIn(normalized)
        if (!context) return null
        val candidates = Regex("(?<!\\d)\\d{4,8}(?!\\d)")
            .findAll(normalized).map { it.value }.distinct().toList()
        return candidates.singleOrNull()
    }
}
