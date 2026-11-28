package ir.smsentry.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OtpParserTest {
    @Test fun extractsPersianOtp() {
        assertEquals("246810", OtpParser.extract("رمز ورود شما ۲۴۶۸۱۰ است"))
    }

    @Test fun requiresOtpContext() {
        assertNull(OtpParser.extract("شماره پیگیری 246810"))
    }

    @Test fun refusesAmbiguousMessages() {
        assertNull(OtpParser.extract("کد 1234 و شماره 5678"))
    }

    @Test fun supportsArabicIndicDigits() {
        assertEquals("123456", OtpParser.extract("OTP: ١٢٣٤٥٦"))
    }
}
