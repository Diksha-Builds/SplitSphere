package com.splitsphere.util;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class InviteCodeUtilTest {

    @Test
    void generate_defaultLengthAndSafeAlphabet() {
        String code = InviteCodeUtil.generate();
        assertEquals(8, code.length());
        assertTrue(code.matches("^[ABCDEFGHJKLMNPQRSTUVWXYZ23456789]{8}$"));
    }

    @Test
    void generate_customLengthWorks() {
        String code = InviteCodeUtil.generate(12);
        assertEquals(12, code.length());
    }

    @Test
    void generate_invalidLengthThrows() {
        assertThrows(IllegalArgumentException.class, () -> InviteCodeUtil.generate(5));
        assertThrows(IllegalArgumentException.class, () -> InviteCodeUtil.generate(21));
    }

    @Test
    void generate_producesHighUniqueness() {
        Set<String> codes = new HashSet<>();
        for (int i = 0; i < 200; i++) {
            codes.add(InviteCodeUtil.generate());
        }
        assertEquals(200, codes.size());
    }
}
