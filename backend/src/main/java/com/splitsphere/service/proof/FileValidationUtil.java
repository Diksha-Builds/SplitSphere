package com.splitsphere.service.proof;

import com.splitsphere.exception.ValidationException;

import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * Security utilities for M6 payment proof uploads:
 * extension allowlist, MIME verification, magic-byte file signature check,
 * filename sanitization, UUID naming, and path-traversal protection.
 */
public final class FileValidationUtil {

    public static final long HARD_MAX_BYTES = 5L * 1024L * 1024L; // 5 MB (matches DB CHECK constraint)
    private static final Set<String> ALLOWED_EXTENSIONS = Set.of("jpg", "jpeg", "png", "pdf");

    private static final byte[] PNG_SIG = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A};
    private static final byte[] PDF_SIG = new byte[]{0x25, 0x50, 0x44, 0x46, 0x2D}; // %PDF-

    private FileValidationUtil() {
    }

    public record ValidatedProofFile(
            String sanitizedOriginalName,
            String canonicalExtension,
            String verifiedMimeType,
            String storedFilename) {
    }

    public static ValidatedProofFile validate(
            String rawFilename,
            String declaredMimeType,
            byte[] headerBytes,
            long fileSizeBytes,
            long configuredMaxBytes) {

        long maxAllowed = Math.min(Math.max(configuredMaxBytes, 1L), HARD_MAX_BYTES);
        if (fileSizeBytes <= 0) {
            throw new ValidationException("proofFile", "EMPTY_FILE", "Uploaded payment proof file cannot be empty.");
        }
        if (fileSizeBytes > maxAllowed) {
            throw new ValidationException("proofFile", "FILE_TOO_LARGE",
                    "Payment proof file exceeds the maximum allowed size of 5 MB.");
        }

        if (rawFilename != null && (rawFilename.contains("..") || rawFilename.contains("\0"))) {
            throw new ValidationException("proofFile", "INVALID_FILENAME", "Filename contains disallowed path sequences.");
        }
        String sanitized = sanitizeFilename(rawFilename);

        String ext = extractExtension(sanitized);
        if (!ALLOWED_EXTENSIONS.contains(ext)) {
            throw new ValidationException("proofFile", "INVALID_FILE_TYPE",
                    "Only JPG, JPEG, PNG, and PDF files are allowed.");
        }

        String expectedMime = extensionToMime(ext);
        if (declaredMimeType != null && !declaredMimeType.isBlank()) {
            String normalizedMime = declaredMimeType.trim().toLowerCase(Locale.ROOT);
            // Strip optional charset or params
            int semi = normalizedMime.indexOf(';');
            if (semi >= 0) {
                normalizedMime = normalizedMime.substring(0, semi).trim();
            }
            // Accept image/jpg as alias for image/jpeg from some browsers
            if ("image/jpg".equals(normalizedMime)) {
                normalizedMime = "image/jpeg";
            }
            if (!expectedMime.equals(normalizedMime)) {
                throw new ValidationException("proofFile", "MIME_TYPE_MISMATCH",
                        "Declared MIME type does not match the file extension.");
            }
        }

        if (!matchesMagicBytes(expectedMime, headerBytes)) {
            throw new ValidationException("proofFile", "FILE_SIGNATURE_MISMATCH",
                    "File content signature does not match the declared file type.");
        }

        String canonicalExt = "jpeg".equals(ext) ? "jpg" : ext;
        String storedFilename = UUID.randomUUID() + "." + canonicalExt;
        return new ValidatedProofFile(sanitized, canonicalExt, expectedMime, storedFilename);
    }

    public static String sanitizeFilename(String rawFilename) {
        if (rawFilename == null || rawFilename.isBlank()) {
            throw new ValidationException("proofFile", "FILENAME_REQUIRED", "A valid filename is required.");
        }
        String name = rawFilename.replace('\\', '/');
        int lastSlash = name.lastIndexOf('/');
        if (lastSlash >= 0) {
            name = name.substring(lastSlash + 1);
        }
        name = name.trim();
        // Remove control characters and keep safe filename characters
        name = name.replaceAll("[\\r\\n\\t\\x00]", "").replaceAll("[^A-Za-z0-9._\\- ]", "_");
        if (name.isEmpty() || ".".equals(name) || "..".equals(name)) {
            throw new ValidationException("proofFile", "INVALID_FILENAME", "Uploaded filename is invalid.");
        }
        if (name.length() > 255) {
            String ext = extractExtension(name);
            int maxBase = Math.max(1, 255 - (ext.isEmpty() ? 0 : ext.length() + 1));
            name = name.substring(0, maxBase) + (ext.isEmpty() ? "" : "." + ext);
        }
        return name;
    }

    public static Path resolveSafePath(Path storageRoot, String relativePath) {
        if (relativePath == null || relativePath.isBlank() || relativePath.contains("\0")) {
            throw new ValidationException("proof", "INVALID_PATH", "Invalid storage path.");
        }
        Path normalizedRoot = storageRoot.toAbsolutePath().normalize();
        Path resolved = normalizedRoot.resolve(relativePath).normalize();
        if (!resolved.startsWith(normalizedRoot)) {
            throw new ValidationException("proof", "PATH_TRAVERSAL", "Resolved file path escapes storage root.");
        }
        return resolved;
    }

    public static boolean matchesMagicBytes(String mimeType, byte[] header) {
        if (header == null) {
            return false;
        }
        return switch (mimeType) {
            case "image/jpeg" -> header.length >= 3
                    && (header[0] & 0xFF) == 0xFF
                    && (header[1] & 0xFF) == 0xD8
                    && (header[2] & 0xFF) == 0xFF;
            case "image/png" -> startsWith(header, PNG_SIG);
            case "application/pdf" -> startsWith(header, PDF_SIG);
            default -> false;
        };
    }

    private static boolean startsWith(byte[] data, byte[] prefix) {
        if (data.length < prefix.length) {
            return false;
        }
        for (int i = 0; i < prefix.length; i++) {
            if (data[i] != prefix[i]) {
                return false;
            }
        }
        return true;
    }

    private static String extractExtension(String filename) {
        int dot = filename.lastIndexOf('.');
        if (dot <= 0 || dot == filename.length() - 1) {
            return "";
        }
        return filename.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    public static String sha256Hex(byte[] content) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(content == null ? new byte[0] : content);
            StringBuilder sb = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 algorithm not available.", e);
        }
    }

    private static String extensionToMime(String ext) {
        return switch (ext) {
            case "jpg", "jpeg" -> "image/jpeg";
            case "png" -> "image/png";
            case "pdf" -> "application/pdf";
            default -> throw new ValidationException("proofFile", "INVALID_FILE_TYPE",
                    "Only JPG, JPEG, PNG, and PDF files are allowed.");
        };
    }
}
