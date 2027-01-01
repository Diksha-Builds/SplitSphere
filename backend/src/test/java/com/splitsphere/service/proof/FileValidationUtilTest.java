package com.splitsphere.service.proof;

import com.splitsphere.exception.ValidationException;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.nio.file.Paths;

import static org.junit.jupiter.api.Assertions.*;

class FileValidationUtilTest {

    private static final byte[] JPEG_BYTES = new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0x00, 0x10};
    private static final byte[] PNG_BYTES = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x00};
    private static final byte[] PDF_BYTES = new byte[]{0x25, 0x50, 0x44, 0x46, 0x2D, 0x31, 0x2E, 0x37};
    private static final long MAX_5MB = 5L * 1024L * 1024L;

    @Test
    void validJpegShouldPassAndGenerateUuidFilename() {
        FileValidationUtil.ValidatedProofFile result =
                FileValidationUtil.validate("receipt.jpeg", "image/jpeg", JPEG_BYTES, JPEG_BYTES.length, MAX_5MB);
        assertEquals("image/jpeg", result.verifiedMimeType());
        assertEquals("jpg", result.canonicalExtension());
        assertTrue(result.storedFilename().endsWith(".jpg"));
        assertNotEquals("receipt.jpeg", result.storedFilename());
    }

    @Test
    void validPngAndPdfShouldPass() {
        FileValidationUtil.ValidatedProofFile png =
                FileValidationUtil.validate("shot.png", "image/png", PNG_BYTES, PNG_BYTES.length, MAX_5MB);
        assertEquals("image/png", png.verifiedMimeType());

        FileValidationUtil.ValidatedProofFile pdf =
                FileValidationUtil.validate("invoice.pdf", "application/pdf", PDF_BYTES, PDF_BYTES.length, MAX_5MB);
        assertEquals("application/pdf", pdf.verifiedMimeType());
    }

    @Test
    void shouldRejectDisallowedExtension() {
        assertThrows(ValidationException.class, () ->
                FileValidationUtil.validate("evil.svg", "image/svg+xml", PDF_BYTES, 100, MAX_5MB));
        assertThrows(ValidationException.class, () ->
                FileValidationUtil.validate("script.exe", "application/octet-stream", PDF_BYTES, 100, MAX_5MB));
    }

    @Test
    void shouldRejectMagicByteMismatch() {
        assertThrows(ValidationException.class, () ->
                FileValidationUtil.validate("fake.pdf", "application/pdf", PNG_BYTES, PNG_BYTES.length, MAX_5MB));
        assertThrows(ValidationException.class, () ->
                FileValidationUtil.validate("fake.jpg", "image/jpeg", PDF_BYTES, PDF_BYTES.length, MAX_5MB));
    }

    @Test
    void shouldRejectMimeTypeMismatch() {
        assertThrows(ValidationException.class, () ->
                FileValidationUtil.validate("doc.pdf", "image/png", PDF_BYTES, PDF_BYTES.length, MAX_5MB));
    }

    @Test
    void shouldRejectEmptyAndOversizedFiles() {
        assertThrows(ValidationException.class, () ->
                FileValidationUtil.validate("empty.pdf", "application/pdf", new byte[0], 0, MAX_5MB));
        assertThrows(ValidationException.class, () ->
                FileValidationUtil.validate("huge.pdf", "application/pdf", PDF_BYTES, MAX_5MB + 1, MAX_5MB));
    }

    @Test
    void shouldRejectPathTraversalFilenameAndPath() {
        assertThrows(ValidationException.class, () ->
                FileValidationUtil.validate("../../etc/passwd.pdf", "application/pdf", PDF_BYTES, PDF_BYTES.length, MAX_5MB));

        Path root = Paths.get("C:/splitsphere-data/proofs");
        assertThrows(ValidationException.class, () ->
                FileValidationUtil.resolveSafePath(root, "../secret.txt"));
        assertTrue(FileValidationUtil.resolveSafePath(root, "household-1/settlement-2/abc.pdf")
                .startsWith(root.toAbsolutePath().normalize()));
    }

    @Test
    void sha256HexIsDeterministicAndDistinct() {
        String h1 = FileValidationUtil.sha256Hex(PNG_BYTES);
        String h2 = FileValidationUtil.sha256Hex(PNG_BYTES.clone());
        String h3 = FileValidationUtil.sha256Hex(PDF_BYTES);
        assertEquals(64, h1.length());
        assertEquals(h1, h2);
        assertNotEquals(h1, h3);
    }
}
