package com.splitsphere.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class OtpUtilTest {

    @Test
    void generateSixDigitOtpAlwaysProducesSixDigits() {
        for (int i = 0; i < 50; i++) {
            String otp = OtpUtil.generateSixDigitOtp();
            assertEquals(6, otp.length());
            assertTrue(otp.matches("\\d{6}"), "Expected 6 digits, got: " + otp);
        }
    }

    @Test
    void sha256HexIsDeterministicAndSixtyFourChars() {
        String h1 = OtpUtil.sha256Hex("123456");
        String h2 = OtpUtil.sha256Hex("123456");
        String h3 = OtpUtil.sha256Hex("654321");
        assertEquals(64, h1.length());
        assertEquals(h1, h2);
        assertNotEquals(h1, h3);
    }

    @Test
    void constantTimeEqualsMatchesAndRejectsNullOrMismatch() {
        assertTrue(OtpUtil.constantTimeEquals("abcdef", "abcdef"));
        assertFalse(OtpUtil.constantTimeEquals("abcdef", "abcdeg"));
        assertFalse(OtpUtil.constantTimeEquals(null, "abcdef"));
        assertFalse(OtpUtil.constantTimeEquals("abcdef", null));
    }
}
