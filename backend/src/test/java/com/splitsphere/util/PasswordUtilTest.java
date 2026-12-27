package com.splitsphere.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PasswordUtilTest {

    @Test
    void hashAndVerify_validPasswordSucceeds() {
        String plain = "SplitSphere2026";
        String hash = PasswordUtil.hash(plain);

        assertNotNull(hash);
        assertNotEquals(plain, hash);
        assertTrue(hash.startsWith("$2a$") || hash.startsWith("$2b$"));
        assertTrue(PasswordUtil.verify(plain, hash));
    }

    @Test
    void hash_generatesDifferentSaltsEachTime() {
        String plain = "SamePass123";
        String h1 = PasswordUtil.hash(plain);
        String h2 = PasswordUtil.hash(plain);

        assertNotEquals(h1, h2);
        assertTrue(PasswordUtil.verify(plain, h1));
        assertTrue(PasswordUtil.verify(plain, h2));
    }

    @Test
    void verify_wrongPasswordOrInvalidHashReturnsFalse() {
        String hash = PasswordUtil.hash("Correct123");
        assertFalse(PasswordUtil.verify("Wrong123", hash));
        assertFalse(PasswordUtil.verify(null, hash));
        assertFalse(PasswordUtil.verify("Correct123", null));
        assertFalse(PasswordUtil.verify("Correct123", "not-a-bcrypt-hash"));
    }

    @Test
    void hash_nullOrEmptyThrows() {
        assertThrows(IllegalArgumentException.class, () -> PasswordUtil.hash(null));
        assertThrows(IllegalArgumentException.class, () -> PasswordUtil.hash(""));
    }
}
