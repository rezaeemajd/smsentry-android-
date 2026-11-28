package ir.smsentry.app

/**
 * Deterministic, offline message classification. This class does not delete or intercept SMS.
 * A real inbox filter must be integrated into the default-SMS-app delivery/provider flow.
 */
enum class MessageDecision { ALLOW, PROTECT, BLOCK }

data class SmsRuleResult(
    val decision: MessageDecision,
    val reason: String,
    val matchedRule: String? = null
)

data class SmsRuleSet(
    val blockedSenders: Set<String> = emptySet(),
    val allowedSenders: Set<String> = emptySet(),
    val blockedKeywords: Set<String> = emptySet(),
    val allowedKeywords: Set<String> = emptySet()
)

object SmsRuleEngine {
    private val otpContext = Regex("(?i)(رمز|کد|code|otp|verification|تایید|تأیید|ورود)")
    private val bankContext = Regex(
        "(?i)(بانک|bank|شاپرک|رمز پویا|تراکنش|مانده حساب|موجودی حساب|پرداخت موفق|" +
            "برداشت.{0,25}(ریال|تومان|کارت|حساب)|واریز.{0,25}(ریال|تومان|کارت|حساب)|" +
            "کارت.{0,25}(برداشت|خرید|پرداخت))"
    )
    private val highConfidenceSpam = Regex("(?i)(لغو\\s*11|لغو\\s*تبلیغات|جوایز?\\s*ویژه|برنده\\s*شدید|سود\\s*تضمینی|وام\\s*فوری)")

    fun normalize(input: String): String {
        val digits = mapOf(
            '۰' to '0', '۱' to '1', '۲' to '2', '۳' to '3', '۴' to '4',
            '۵' to '5', '۶' to '6', '۷' to '7', '۸' to '8', '۹' to '9',
            '٠' to '0', '١' to '1', '٢' to '2', '٣' to '3', '٤' to '4',
            '٥' to '5', '٦' to '6', '٧' to '7', '٨' to '8', '٩' to '9'
        )
        return buildString(input.length) {
            input.forEach { ch ->
                when (ch) {
                    'ي' -> append('ی')
                    'ك' -> append('ک')
                    in '\u064b'..'\u065f', '\u0670',
                    '\u200c', '\u200f', '\ufeff' -> Unit
                    else -> append(digits[ch] ?: ch)
                }
            }
        }.lowercase().trim()
    }

    private fun senderMatches(sender: String, rule: String): Boolean {
        val normalizedSender = normalize(sender).filter { it.isLetterOrDigit() || it == '+' }
        val normalizedRule = normalize(rule).filter { it.isLetterOrDigit() || it == '+' }
        if (normalizedSender.isBlank() || normalizedRule.isBlank()) return false
        if (normalizedSender == normalizedRule) return true
        // Short numeric sender IDs can be prefixes; ordinary phone numbers must match exactly.
        return normalizedRule.all(Char::isDigit) &&
            normalizedRule.length in 3..6 &&
            normalizedSender.startsWith(normalizedRule)
    }

    fun classify(sender: String, body: String, rules: SmsRuleSet = SmsRuleSet()): SmsRuleResult {
        val normalizedBody = normalize(body)

        rules.allowedSenders.firstOrNull { senderMatches(sender, it) }
            ?.let { return SmsRuleResult(MessageDecision.ALLOW, "شماره در فهرست مجاز است", it) }
        rules.allowedKeywords.map(::normalize).firstOrNull { it.isNotBlank() && normalizedBody.contains(it) }
            ?.let { return SmsRuleResult(MessageDecision.ALLOW, "پیام شامل واژه مجاز است", it) }

        // Conservative protection: likely OTP and financial messages are never auto-blocked.
        if (otpContext.containsMatchIn(normalizedBody)) {
            return SmsRuleResult(MessageDecision.PROTECT, "احتمالاً پیام رمز یا تأیید هویت است")
        }
        if (bankContext.containsMatchIn(normalizedBody)) {
            return SmsRuleResult(MessageDecision.PROTECT, "احتمالاً پیام بانکی یا تراکنشی است")
        }

        rules.blockedSenders.firstOrNull { senderMatches(sender, it) }
            ?.let { return SmsRuleResult(MessageDecision.BLOCK, "شماره با قانون مسدودسازی تطبیق دارد", it) }
        rules.blockedKeywords.map(::normalize).firstOrNull { it.isNotBlank() && normalizedBody.contains(it) }
            ?.let { return SmsRuleResult(MessageDecision.BLOCK, "متن با واژه مسدودشده تطبیق دارد", it) }

        if (highConfidenceSpam.containsMatchIn(normalizedBody)) {
            return SmsRuleResult(MessageDecision.BLOCK, "الگوی تبلیغاتی پر اطمینان شناسایی شد")
        }
        return SmsRuleResult(MessageDecision.ALLOW, "قانون مسدودسازی تطبیق نداشت")
    }
}
