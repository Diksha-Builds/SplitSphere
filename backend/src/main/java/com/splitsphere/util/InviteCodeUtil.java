package com.splitsphere.util;

import java.security.SecureRandom;

/**
 * Generates cryptographically strong uppercase alphanumeric household invitation codes.
 * Omits visually ambiguous characters (0, O, 1, I) for easier sharing.
 */
public final class InviteCodeUtil {

    private static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final SecureRandom RANDOM = new SecureRandom();
    public static final int DEFAULT_LENGTH = 8;

    private InviteCodeUtil() {
    }

    public static String generate() {
        return generate(DEFAULT_LENGTH);
    }

    public static String generate(int length) {
        if (length < 6 || length > 20) {
            throw new IllegalArgumentException("Invite code length must be between 6 and 20.");
        }
        StringBuilder sb = new StringBuilder(length);
        for (int i = 0; i < length; i++) {
            sb.append(ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length())));
        }
        return sb.toString();
    }
}
