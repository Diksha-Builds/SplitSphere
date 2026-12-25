package com.splitsphere.config;

import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;

/**
 * Loads application configuration from application.properties on the classpath.
 * Credentials are never printed or exposed in logs or error messages.
 */
public final class AppConfig {

    private static final String PROPERTIES_FILE = "application.properties";
    private static final Properties PROPERTIES = new Properties();
    private static volatile boolean loaded = false;

    private AppConfig() {
    }

    public static synchronized void load() {
        if (loaded) {
            return;
        }
        try (InputStream in = AppConfig.class.getClassLoader().getResourceAsStream(PROPERTIES_FILE)) {
            if (in == null) {
                throw new IllegalStateException(
                        "Missing " + PROPERTIES_FILE + " in classpath. Copy application.properties.example and configure it locally.");
            }
            PROPERTIES.load(in);
            loaded = true;
        } catch (IOException e) {
            throw new IllegalStateException("Failed to read " + PROPERTIES_FILE, e);
        }
    }

    private static String getRequired(String key) {
        ensureLoaded();
        String value = PROPERTIES.getProperty(key);
        if (value == null || value.isBlank()) {
            throw new IllegalStateException("Required configuration property is missing: " + key);
        }
        return value.trim();
    }

    private static int getInt(String key, int defaultValue) {
        ensureLoaded();
        String value = PROPERTIES.getProperty(key);
        if (value == null || value.isBlank()) {
            return defaultValue;
        }
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }

    private static void ensureLoaded() {
        if (!loaded) {
            load();
        }
    }

    public static String getDbUrl() {
        return getRequired("db.url");
    }

    public static String getDbUsername() {
        return getRequired("db.username");
    }

    public static String getDbPassword() {
        ensureLoaded();
        String value = PROPERTIES.getProperty("db.password");
        if (value == null) {
            throw new IllegalStateException("Required configuration property is missing: db.password");
        }
        return value;
    }

    public static int getDbPoolMaxSize() {
        return getInt("db.pool.maximumPoolSize", 10);
    }

    public static int getDbPoolMinIdle() {
        return getInt("db.pool.minimumIdle", 2);
    }

    public static long getDbPoolConnectionTimeoutMs() {
        return getInt("db.pool.connectionTimeoutMs", 10000);
    }

    public static int getInvitationDefaultExpiryDays() {
        return getInt("invitation.default.expiry.days", 7);
    }

    public static int getInvitationCodeLength() {
        return getInt("invitation.code.length", 8);
    }

    public static String getProofStorageDir() {
        ensureLoaded();
        String value = PROPERTIES.getProperty("proof.storage.dir");
        if (value == null || value.isBlank()) {
            return System.getProperty("java.io.tmpdir") + "/splitsphere-proofs";
        }
        return value.trim();
    }

    public static long getProofMaxFileSizeBytes() {
        ensureLoaded();
        String value = PROPERTIES.getProperty("proof.max.file.size.bytes");
        if (value == null || value.isBlank()) {
            return 5L * 1024L * 1024L;
        }
        try {
            long parsed = Long.parseLong(value.trim());
            return parsed > 0 ? parsed : 5L * 1024L * 1024L;
        } catch (NumberFormatException e) {
            return 5L * 1024L * 1024L;
        }
    }
}
