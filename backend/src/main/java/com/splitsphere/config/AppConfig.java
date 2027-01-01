package com.splitsphere.config;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Properties;
import java.util.stream.Collectors;

/**
 * Loads application configuration from external sources first so database
 * credentials are never required to be packaged inside splitsphere.war.
 *
 * Resolution order (first found properties file is loaded, then environment
 * variables override individual keys):
 *   1. JVM system property: -Dsplitsphere.config=/path/to/splitsphere.properties
 *   2. Environment variable: SPLITSPHERE_CONFIG=/path/to/splitsphere.properties
 *   3. Tomcat conf file: ${catalina.base}/conf/splitsphere.properties
 *   4. Optional classpath fallback: application.properties (local dev only)
 *
 * Individual environment variable overrides:
 *   DB_URL, DB_USERNAME, DB_PASSWORD, DB_POOL_MAX_SIZE, DB_POOL_MIN_IDLE,
 *   DB_POOL_TIMEOUT_MS, PROOF_STORAGE_DIR, PROOF_MAX_FILE_SIZE_BYTES,
 *   INVITATION_DEFAULT_EXPIRY_DAYS, INVITATION_CODE_LENGTH, CORS_ALLOWED_ORIGINS
 *
 * Credentials are never printed or exposed in logs or error messages.
 */
public final class AppConfig {

    public static final String SYS_PROP_CONFIG_PATH = "splitsphere.config";
    public static final String ENV_CONFIG_PATH = "SPLITSPHERE_CONFIG";
    private static final String CLASSPATH_FILE = "application.properties";
    private static final String TOMCAT_CONF_NAME = "splitsphere.properties";

    private static final Properties PROPERTIES = new Properties();
    private static volatile boolean loaded = false;
    private static volatile String loadedSource = "uninitialized";

    private AppConfig() {
    }

    public static synchronized void load() {
        if (loaded) {
            return;
        }

        PROPERTIES.clear();
        boolean fileLoaded = false;

        // 1. Explicit JVM system property
        String sysPath = System.getProperty(SYS_PROP_CONFIG_PATH);
        if (sysPath != null && !sysPath.isBlank()) {
            fileLoaded = loadFromPath(Paths.get(sysPath.trim()), "system property " + SYS_PROP_CONFIG_PATH, true);
        }

        // 2. Explicit environment variable
        if (!fileLoaded) {
            String envPath = System.getenv(ENV_CONFIG_PATH);
            if (envPath != null && !envPath.isBlank()) {
                fileLoaded = loadFromPath(Paths.get(envPath.trim()), "env " + ENV_CONFIG_PATH, true);
            }
        }

        // 3. External Tomcat conf/splitsphere.properties
        if (!fileLoaded) {
            String catalinaBase = System.getProperty("catalina.base");
            if (catalinaBase != null && !catalinaBase.isBlank()) {
                Path tomcatConf = Paths.get(catalinaBase.trim(), "conf", TOMCAT_CONF_NAME);
                fileLoaded = loadFromPath(tomcatConf, "Tomcat conf/" + TOMCAT_CONF_NAME, false);
            }
        }

        // 4. Optional classpath fallback (local dev only; excluded from WAR packaging)
        if (!fileLoaded) {
            try (InputStream in = AppConfig.class.getClassLoader().getResourceAsStream(CLASSPATH_FILE)) {
                if (in != null) {
                    PROPERTIES.load(in);
                    loadedSource = "classpath:" + CLASSPATH_FILE;
                    fileLoaded = true;
                }
            } catch (IOException e) {
                throw new IllegalStateException("Failed to read classpath " + CLASSPATH_FILE, e);
            }
        }

        if (!fileLoaded) {
            // Allow pure environment-variable configuration without requiring a file.
            if (hasEnv("DB_URL") && hasEnv("DB_USERNAME") && hasEnv("DB_PASSWORD")) {
                loadedSource = "environment";
            } else {
                throw new IllegalStateException(
                        "Missing SplitSphere configuration. Provide an external config via "
                                + "-D" + SYS_PROP_CONFIG_PATH + "=<path>, env " + ENV_CONFIG_PATH
                                + ", ${catalina.base}/conf/" + TOMCAT_CONF_NAME
                                + ", or env vars DB_URL/DB_USERNAME/DB_PASSWORD.");
            }
        }

        loaded = true;
    }

    private static boolean loadFromPath(Path path, String label, boolean requiredIfSpecified) {
        if (!Files.isRegularFile(path)) {
            if (requiredIfSpecified) {
                throw new IllegalStateException("Configured properties file not found (" + label + "): " + path.toAbsolutePath());
            }
            return false;
        }
        try (InputStream in = Files.newInputStream(path)) {
            PROPERTIES.load(in);
            loadedSource = label;
            return true;
        } catch (IOException e) {
            throw new IllegalStateException("Failed to read properties file (" + label + ").", e);
        }
    }

    private static boolean hasEnv(String name) {
        String val = System.getenv(name);
        return val != null && !val.isBlank();
    }

    private static String getPropertyOrEnv(String propKey, String envKey) {
        String envVal = envKey == null ? null : System.getenv(envKey);
        if (envVal != null && !envVal.isEmpty()) {
            return envVal;
        }
        ensureLoaded();
        return PROPERTIES.getProperty(propKey);
    }

    private static String getRequired(String propKey, String envKey) {
        String value = getPropertyOrEnv(propKey, envKey);
        if (value == null || value.isBlank()) {
            throw new IllegalStateException("Required configuration property is missing: " + propKey
                    + (envKey != null ? " (or env " + envKey + ")" : ""));
        }
        return value.trim();
    }

    private static int getInt(String propKey, String envKey, int defaultValue) {
        String value = getPropertyOrEnv(propKey, envKey);
        if (value == null || value.isBlank()) {
            return defaultValue;
        }
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }

    private static String getOptionalPropertyOrEnv(String propKey, String envKey) {
        String envVal = envKey == null ? null : System.getenv(envKey);
        if (envVal != null && !envVal.isEmpty()) {
            return envVal;
        }
        if (!loaded) {
            try {
                load();
            } catch (IllegalStateException e) {
                return null;
            }
        }
        return PROPERTIES.getProperty(propKey);
    }

    private static boolean getBoolean(String propKey, String envKey, boolean defaultValue) {
        String value = getOptionalPropertyOrEnv(propKey, envKey);
        if (value == null || value.isBlank()) {
            return defaultValue;
        }
        String normalized = value.trim().toLowerCase();
        if ("true".equals(normalized) || "1".equals(normalized) || "yes".equals(normalized)) {
            return true;
        }
        if ("false".equals(normalized) || "0".equals(normalized) || "no".equals(normalized)) {
            return false;
        }
        return defaultValue;
    }

    private static void ensureLoaded() {
        if (!loaded) {
            load();
        }
    }

    public static String getLoadedSource() {
        ensureLoaded();
        return loadedSource;
    }

    public static String getDbUrl() {
        return getRequired("db.url", "DB_URL");
    }

    public static String getDbUsername() {
        return getRequired("db.username", "DB_USERNAME");
    }

    public static String getDbPassword() {
        String value = getPropertyOrEnv("db.password", "DB_PASSWORD");
        if (value == null) {
            throw new IllegalStateException("Required configuration property is missing: db.password (or env DB_PASSWORD)");
        }
        return value;
    }

    public static int getDbPoolMaxSize() {
        return getInt("db.pool.maximumPoolSize", "DB_POOL_MAX_SIZE", 10);
    }

    public static int getDbPoolMinIdle() {
        return getInt("db.pool.minimumIdle", "DB_POOL_MIN_IDLE", 2);
    }

    public static long getDbPoolConnectionTimeoutMs() {
        return getInt("db.pool.connectionTimeoutMs", "DB_POOL_TIMEOUT_MS", 10000);
    }

    public static int getInvitationDefaultExpiryDays() {
        return getInt("invitation.default.expiry.days", "INVITATION_DEFAULT_EXPIRY_DAYS", 7);
    }

    public static int getInvitationCodeLength() {
        return getInt("invitation.code.length", "INVITATION_CODE_LENGTH", 8);
    }

    public static String getProofStorageDir() {
        String value = getPropertyOrEnv("proof.storage.dir", "PROOF_STORAGE_DIR");
        if (value == null || value.isBlank()) {
            return System.getProperty("user.home") + "/splitsphere-data/proofs";
        }
        return value.trim();
    }

    public static long getProofMaxFileSizeBytes() {
        String value = getPropertyOrEnv("proof.max.file.size.bytes", "PROOF_MAX_FILE_SIZE_BYTES");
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

    /**
     * Comma-separated allowlist of origins permitted for cross-origin dev requests
     * (e.g., Live Server at http://localhost:5500,http://127.0.0.1:5500).
     * Never returns wildcard "*". Empty list disables CORS headers cleanly.
     */
    public static List<String> getCorsAllowedOrigins() {
        String value = System.getenv("CORS_ALLOWED_ORIGINS");
        if (value == null) {
            if (!loaded) {
                try {
                    load();
                } catch (IllegalStateException e) {
                    return Collections.emptyList();
                }
            }
            value = PROPERTIES.getProperty("cors.allowed.origins");
        }
        if (value == null || value.isBlank()) {
            return Collections.emptyList();
        }
        return Arrays.stream(value.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty() && !"*".equals(s))
                .collect(Collectors.toList());
    }

    /**
     * SMTP email verification is enforced ONLY when SMTP settings are configured
     * in splitsphere.properties or environment variables.
     */
    public static boolean isSmtpConfigured() {
        String host = getOptionalPropertyOrEnv("smtp.host", "SMTP_HOST");
        if (host == null || host.isBlank()) {
            return false;
        }
        if (!isSmtpAuthEnabled()) {
            return true;
        }
        String user = getOptionalPropertyOrEnv("smtp.username", "SMTP_USERNAME");
        String pass = getOptionalPropertyOrEnv("smtp.password", "SMTP_PASSWORD");
        return user != null && !user.isBlank() && pass != null && !pass.isBlank();
    }

    public static String getSmtpHost() {
        String value = getOptionalPropertyOrEnv("smtp.host", "SMTP_HOST");
        return value == null ? "" : value.trim();
    }

    public static int getSmtpPort() {
        String value = getOptionalPropertyOrEnv("smtp.port", "SMTP_PORT");
        if (value == null || value.isBlank()) {
            return 587;
        }
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException e) {
            return 587;
        }
    }

    public static String getSmtpUsername() {
        String value = getOptionalPropertyOrEnv("smtp.username", "SMTP_USERNAME");
        return value == null ? "" : value.trim();
    }

    public static String getSmtpPassword() {
        String value = getOptionalPropertyOrEnv("smtp.password", "SMTP_PASSWORD");
        return value == null ? "" : value;
    }

    public static String getSmtpFrom() {
        String value = getOptionalPropertyOrEnv("smtp.from", "SMTP_FROM");
        if (value != null && !value.isBlank()) {
            return value.trim();
        }
        return getSmtpUsername();
    }

    public static boolean isSmtpAuthEnabled() {
        return getBoolean("smtp.auth", "SMTP_AUTH", true);
    }

    public static boolean isSmtpStartTlsEnabled() {
        return getBoolean("smtp.starttls.enable", "SMTP_STARTTLS_ENABLE", true);
    }

    public static boolean isSmtpSslEnabled() {
        return getBoolean("smtp.ssl.enable", "SMTP_SSL_ENABLE", false);
    }

    public static int getOtpExpiryMinutes() {
        String value = getOptionalPropertyOrEnv("otp.expiry.minutes", "OTP_EXPIRY_MINUTES");
        if (value == null || value.isBlank()) {
            return 10;
        }
        try {
            int parsed = Integer.parseInt(value.trim());
            return parsed > 0 ? parsed : 10;
        } catch (NumberFormatException e) {
            return 10;
        }
    }

    public static int getOtpMaxAttempts() {
        String value = getOptionalPropertyOrEnv("otp.max.attempts", "OTP_MAX_ATTEMPTS");
        if (value == null || value.isBlank()) {
            return 5;
        }
        try {
            int parsed = Integer.parseInt(value.trim());
            return parsed > 0 ? parsed : 5;
        } catch (NumberFormatException e) {
            return 5;
        }
    }

    public static int getOtpResendCooldownSeconds() {
        String value = getOptionalPropertyOrEnv("otp.resend.cooldown.seconds", "OTP_RESEND_COOLDOWN_SECONDS");
        if (value == null || value.isBlank()) {
            return 60;
        }
        try {
            int parsed = Integer.parseInt(value.trim());
            return parsed >= 0 ? parsed : 60;
        } catch (NumberFormatException e) {
            return 60;
        }
    }

    /**
     * Resets cached state (intended for unit tests only).
     */
    public static synchronized void resetForTesting() {
        PROPERTIES.clear();
        loaded = false;
        loadedSource = "uninitialized";
    }
}
