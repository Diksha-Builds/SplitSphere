package com.splitsphere.util;

import com.splitsphere.dto.ApiResponse;
import com.splitsphere.dto.AuthDtos.AuthUserResponse;
import org.junit.jupiter.api.Test;

import java.sql.Timestamp;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;

class JsonUtilTest {

    @Test
    void serializeNulls_keepsDataAndActiveHouseholdExplicitlyNull() {
        AuthUserResponse user = new AuthUserResponse(1, "Diksha", "diksha@example.com", null);
        String okJson = JsonUtil.toJson(ApiResponse.ok("OK", user));
        assertTrue(okJson.contains("\"success\":true"));
        assertTrue(okJson.contains("\"activeHousehold\":null"));
        assertTrue(okJson.contains("\"errors\":[]"));

        String errJson = JsonUtil.toJson(
                ApiResponse.error("Conflict", "role", "ADMIN_TRANSFER_REQUIRED", "Transfer admin first."));
        assertTrue(errJson.contains("\"success\":false"));
        assertTrue(errJson.contains("\"data\":null"));
        assertTrue(errJson.contains("\"field\":\"role\""));
        assertTrue(errJson.contains("\"code\":\"ADMIN_TRANSFER_REQUIRED\""));
    }

    @Test
    void timestamp_serializesAsIso8601() {
        Timestamp ts = Timestamp.from(Instant.parse("2026-12-24T05:00:00Z"));
        String json = JsonUtil.toJson(ts);
        assertEquals("\"2026-12-24T05:00:00Z\"", json);
    }
}
