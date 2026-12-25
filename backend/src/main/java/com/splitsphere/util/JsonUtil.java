package com.splitsphere.util;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonDeserializer;
import com.google.gson.JsonPrimitive;
import com.google.gson.JsonSerializer;
import com.google.gson.JsonSyntaxException;
import com.splitsphere.dto.ApiResponse;
import com.splitsphere.exception.ValidationException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * Shared Gson serialization and HTTP JSON request/response utilities.
 * Uses serializeNulls() so fields like data: null and activeHousehold: null
 * always match docs/api-contract.md.
 */
public final class JsonUtil {

    private static final Gson GSON = new GsonBuilder()
            .serializeNulls()
            .registerTypeAdapter(LocalDate.class,
                    (JsonSerializer<LocalDate>) (src, type, ctx) ->
                            new JsonPrimitive(src.format(DateTimeFormatter.ISO_LOCAL_DATE)))
            .registerTypeAdapter(LocalDate.class,
                    (JsonDeserializer<LocalDate>) (json, type, ctx) ->
                            LocalDate.parse(json.getAsString(), DateTimeFormatter.ISO_LOCAL_DATE))
            .registerTypeAdapter(LocalDateTime.class,
                    (JsonSerializer<LocalDateTime>) (src, type, ctx) ->
                            new JsonPrimitive(src.format(DateTimeFormatter.ISO_LOCAL_DATE_TIME)))
            .registerTypeAdapter(LocalDateTime.class,
                    (JsonDeserializer<LocalDateTime>) (json, type, ctx) ->
                            LocalDateTime.parse(json.getAsString(), DateTimeFormatter.ISO_LOCAL_DATE_TIME))
            .registerTypeAdapter(Timestamp.class,
                    (JsonSerializer<Timestamp>) (src, type, ctx) ->
                            new JsonPrimitive(src.toInstant().toString()))
            .registerTypeAdapter(Timestamp.class,
                    (JsonDeserializer<Timestamp>) (json, type, ctx) ->
                            Timestamp.from(Instant.parse(json.getAsString())))
            .create();

    private JsonUtil() {
    }

    public static Gson gson() {
        return GSON;
    }

    public static String toJson(Object value) {
        return GSON.toJson(value);
    }

    public static <T> T fromJson(String json, Class<T> clazz) {
        return GSON.fromJson(json, clazz);
    }

    /**
     * Parses a JSON request body into the target DTO class.
     */
    public static <T> T readBody(HttpServletRequest req, Class<T> clazz) throws IOException {
        try (Reader reader = req.getReader()) {
            T dto = GSON.fromJson(reader, clazz);
            if (dto == null) {
                throw new ValidationException("body", "EMPTY_BODY", "Request body cannot be empty.");
            }
            return dto;
        } catch (JsonSyntaxException e) {
            throw new ValidationException("body", "INVALID_JSON", "Request body contains malformed JSON.");
        }
    }

    /**
     * Writes an ApiResponse JSON payload with UTF-8 encoding and no-cache headers.
     */
    public static void writeJson(HttpServletResponse resp, int statusCode, ApiResponse<?> body) throws IOException {
        resp.setStatus(statusCode);
        resp.setCharacterEncoding(StandardCharsets.UTF_8.name());
        resp.setContentType("application/json; charset=UTF-8");
        resp.setHeader("Cache-Control", "no-store");
        resp.setHeader("X-Content-Type-Options", "nosniff");
        resp.getWriter().write(GSON.toJson(body));
    }
}
