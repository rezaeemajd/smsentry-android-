package ir.smsentry.app

import org.junit.Assert.assertEquals
import org.junit.Test

class SmsRuleEngineTest {
    @Test fun normalizesPersianArabicLettersAndDigits() {
        assertEquals("کد 123", SmsRuleEngine.normalize("كُد ۱۲۳"))
        assertEquals("ی", SmsRuleEngine.normalize("ي"))
    }

    @Test fun allowSenderHasPriority() {
        val result = SmsRuleEngine.classify(
            "3000", "تبلیغ وام فوری", SmsRuleSet(allowedSenders = setOf("3000"))
        )
        assertEquals(MessageDecision.ALLOW, result.decision)
    }

    @Test fun otpIsProtectedEvenIfKeywordIsBlocked() {
        val result = SmsRuleEngine.classify(
            "1000", "کد تایید ورود شما ۱۲۳۴ است",
            SmsRuleSet(blockedKeywords = setOf("کد"))
        )
        assertEquals(MessageDecision.PROTECT, result.decision)
    }

    @Test fun bankMessageIsProtected() {
        val result = SmsRuleEngine.classify(
            "BANK", "برداشت از کارت شما انجام شد",
            SmsRuleSet(blockedSenders = setOf("BANK"))
        )
        assertEquals(MessageDecision.PROTECT, result.decision)
    }

    @Test fun userBlockedKeywordBlocksOrdinaryMessage() {
        val result = SmsRuleEngine.classify(
            "5000", "فروش ویژه امروز", SmsRuleSet(blockedKeywords = setOf("فروش ویژه"))
        )
        assertEquals(MessageDecision.BLOCK, result.decision)
    }

    @Test fun allowedKeywordOverridesBlockedKeyword() {
        val result = SmsRuleEngine.classify(
            "5000", "اطلاعیه مهم مدرسه",
            SmsRuleSet(blockedKeywords = setOf("مدرسه"), allowedKeywords = setOf("اطلاعیه مهم"))
        )
        assertEquals(MessageDecision.ALLOW, result.decision)
    }

    @Test fun normalizedArabicDigitsMatchBlockedPhrase() {
        val result = SmsRuleEngine.classify(
            "5000", "ارسال پیام تبلیغاتی ١٢٣",
            SmsRuleSet(blockedKeywords = setOf("تبلیغاتی 123"))
        )
        assertEquals(MessageDecision.BLOCK, result.decision)
    }

    @Test fun highConfidenceSpamPatternBlocks() {
        val result = SmsRuleEngine.classify("5000", "برنده شدید، جایزه ویژه")
        assertEquals(MessageDecision.BLOCK, result.decision)
    }

    @Test fun senderRuleDoesNotMatchAnArbitrarySubstring() {
        val result = SmsRuleEngine.classify(
            "09121234567", "پیام معمولی", SmsRuleSet(blockedSenders = setOf("123"))
        )
        assertEquals(MessageDecision.ALLOW, result.decision)
    }

    @Test fun shortCodeCanMatchSenderPrefix() {
        val result = SmsRuleEngine.classify(
            "3000123", "تبلیغ فروش", SmsRuleSet(blockedSenders = setOf("3000"))
        )
        assertEquals(MessageDecision.BLOCK, result.decision)
    }
}
