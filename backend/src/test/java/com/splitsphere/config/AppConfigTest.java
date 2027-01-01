package com.splitsphere.config;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AppConfigTest {

    @AfterEach
    void cleanup() {
        System.clearProperty(AppConfig.SYS_PROP_CONFIG_PATH);
        AppConfig.resetForTesting();
    }

    @Test
    void loadsExternalPropertiesViaSystemProperty(@TempDir Path tempDir) throws Exception {
        Path propsFile = tempDir.resolve("splitsphere.properties");
        Files.writeString(propsFile,
                "db.url=jdbc:mysql://localhost:3306/splitsphere\n"
                        + "db.username=testuser\n"
                        + "db.password=testpass\n"
                        + "cors.allowed.origins=http://localhost:5500, *, http://127.0.0.1:5500\n");

        System.setProperty(AppConfig.SYS_PROP_CONFIG_PATH, propsFile.toString());
        AppConfig.resetForTesting();

        assertEquals("jdbc:mysql://localhost:3306/splitsphere", AppConfig.getDbUrl());
        assertEquals("testuser", AppConfig.getDbUsername());
        assertEquals("testpass", AppConfig.getDbPassword());
        List<String> origins = AppConfig.getCorsAllowedOrigins();
        assertEquals(List.of("http://localhost:5500", "http://127.0.0.1:5500"), origins);
        assertTrue(!origins.contains("*"));
    }

    @Test
    void failsCleanlyWhenExplicitConfigFileDoesNotExist(@TempDir Path tempDir) {
        Path missing = tempDir.resolve("does-not-exist.properties");
        System.setProperty(AppConfig.SYS_PROP_CONFIG_PATH, missing.toString());
        AppConfig.resetForTesting();

        assertThrows(IllegalStateException.class, AppConfig::load);
    }

    @Test
    void smtpVerificationEnforcedOnlyWhenSmtpSettingsArePresent(@TempDir Path tempDir) throws Exception {
        Path noSmtp = tempDir.resolve("no-smtp.properties");
        Files.writeString(noSmtp,
                "db.url=jdbc:mysql://localhost:3306/splitsphere\n"
                        + "db.username=testuser\n"
                        + "db.password=testpass\n");
        System.setProperty(AppConfig.SYS_PROP_CONFIG_PATH, noSmtp.toString());
        AppConfig.resetForTesting();
        org.junit.jupiter.api.Assertions.assertFalse(AppConfig.isSmtpConfigured());
        assertEquals(10, AppConfig.getOtpExpiryMinutes());
        assertEquals(5, AppConfig.getOtpMaxAttempts());

        Path withSmtp = tempDir.resolve("with-smtp.properties");
        Files.writeString(withSmtp,
                "db.url=jdbc:mysql://localhost:3306/splitsphere\n"
                        + "db.username=testuser\n"
                        + "db.password=testpass\n"
                        + "smtp.host=smtp.example.com\n"
                        + "smtp.port=587\n"
                        + "smtp.username=user@example.com\n"
                        + "smtp.password=secret-app-pw\n");
        System.setProperty(AppConfig.SYS_PROP_CONFIG_PATH, withSmtp.toString());
        AppConfig.resetForTesting();
        assertTrue(AppConfig.isSmtpConfigured());
        assertEquals("smtp.example.com", AppConfig.getSmtpHost());
        assertEquals(587, AppConfig.getSmtpPort());
        assertEquals("user@example.com", AppConfig.getSmtpFrom());
    }
}
