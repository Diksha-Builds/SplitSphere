package com.splitsphere.servlet;

import com.splitsphere.dto.ApiResponse;
import com.splitsphere.dto.PaymentProofDtos;
import com.splitsphere.exception.NotFoundException;
import com.splitsphere.exception.ValidationException;
import com.splitsphere.service.proof.FileValidationUtil;
import com.splitsphere.service.proof.PaymentProofService;
import com.splitsphere.service.proof.PaymentProofService.AuthorizedProofFile;
import com.splitsphere.util.JsonUtil;
import com.splitsphere.util.ServletUtil;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.MultipartConfig;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.Part;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.util.List;

/**
 * Handles M6 payment proof upload, metadata listing, and authorized binary streaming:
 *   POST /api/v1/settlements/{settlementId}/proofs   (Payer Only, multipart field: proofFile)
 *   GET  /api/v1/settlements/{settlementId}/proofs   (Payer & Payee Only)
 *   GET  /api/v1/proofs/{proofId}/file               (Payer & Payee Only)
 */
@WebServlet(name = "PaymentProofServlet", urlPatterns = {
        "/api/v1/settlements/*",
        "/api/v1/proofs/*"
})
@MultipartConfig(
        fileSizeThreshold = 1024 * 1024,
        maxFileSize = FileValidationUtil.HARD_MAX_BYTES,
        maxRequestSize = FileValidationUtil.HARD_MAX_BYTES + (1024 * 1024)
)
public class PaymentProofServlet extends HttpServlet {

    private final PaymentProofService proofService = new PaymentProofService();

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        String servletPath = req.getServletPath();
        String[] parts = splitPath(req.getPathInfo());
        try {
            int userId = ServletUtil.requireAuthenticatedUserId(req);

            if ("/api/v1/settlements".equals(servletPath)
                    && parts.length == 2
                    && "proofs".equals(parts[1])) {

                int settlementId = ServletUtil.parsePositiveInt(parts[0], "settlementId");
                String contentType = req.getContentType();
                if (contentType == null || !contentType.toLowerCase().startsWith("multipart/form-data")) {
                    throw new ValidationException("proofFile", "MULTIPART_REQUIRED",
                            "Upload request must use multipart/form-data.");
                }

                Part filePart;
                try {
                    filePart = req.getPart("proofFile");
                } catch (IllegalStateException ex) {
                    throw new ValidationException("proofFile", "FILE_TOO_LARGE",
                            "Payment proof file exceeds the maximum allowed size of 5 MB.");
                } catch (ServletException ex) {
                    throw new ValidationException("proofFile", "INVALID_MULTIPART",
                            "Unable to read uploaded multipart file.");
                }

                if (filePart == null || filePart.getSize() <= 0) {
                    throw new ValidationException("proofFile", "FILE_REQUIRED",
                            "Please attach a payment proof file under field 'proofFile'.");
                }

                PaymentProofDtos.ProofResponse uploaded;
                try (InputStream in = filePart.getInputStream()) {
                    uploaded = proofService.uploadProof(
                            settlementId,
                            userId,
                            filePart.getSubmittedFileName(),
                            filePart.getContentType(),
                            filePart.getSize(),
                            in
                    );
                }

                JsonUtil.writeJson(resp, HttpServletResponse.SC_CREATED,
                        ApiResponse.ok("Payment proof uploaded successfully.", uploaded));
                return;
            }

            throw new NotFoundException("endpoint", "NOT_FOUND", "Payment proof endpoint not found.");
        } catch (Exception ex) {
            ServletUtil.handleException(resp, ex);
        }
    }

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        String servletPath = req.getServletPath();
        String[] parts = splitPath(req.getPathInfo());
        try {
            int userId = ServletUtil.requireAuthenticatedUserId(req);

            if ("/api/v1/settlements".equals(servletPath)
                    && parts.length == 2
                    && "proofs".equals(parts[1])) {
                int settlementId = ServletUtil.parsePositiveInt(parts[0], "settlementId");
                List<PaymentProofDtos.ProofResponse> proofs = proofService.listProofs(settlementId, userId);
                JsonUtil.writeJson(resp, HttpServletResponse.SC_OK,
                        ApiResponse.ok("Payment proofs retrieved.", proofs));
                return;
            }

            if ("/api/v1/proofs".equals(servletPath)
                    && parts.length == 2
                    && "file".equals(parts[1])) {
                int proofId = ServletUtil.parsePositiveInt(parts[0], "proofId");
                AuthorizedProofFile authorized = proofService.getAuthorizedProofFile(proofId, userId);

                boolean download = "true".equalsIgnoreCase(req.getParameter("download"));
                String safeName = FileValidationUtil.sanitizeFilename(authorized.proof().getOriginalFilename())
                        .replace("\"", "");

                resp.setStatus(HttpServletResponse.SC_OK);
                resp.setContentType(authorized.proof().getMimeType());
                resp.setContentLengthLong(Files.size(authorized.filePath()));
                resp.setHeader("X-Content-Type-Options", "nosniff");
                resp.setHeader("Cache-Control", "private, no-store");
                resp.setHeader("Content-Disposition",
                        (download ? "attachment" : "inline") + "; filename=\"" + safeName + "\"");

                try (InputStream in = Files.newInputStream(authorized.filePath());
                     OutputStream out = resp.getOutputStream()) {
                    in.transferTo(out);
                }
                return;
            }

            throw new NotFoundException("endpoint", "NOT_FOUND", "Payment proof endpoint not found.");
        } catch (Exception ex) {
            if (!resp.isCommitted()) {
                ServletUtil.handleException(resp, ex);
            }
        }
    }

    private String[] splitPath(String pathInfo) {
        if (pathInfo == null || pathInfo.isBlank() || "/".equals(pathInfo)) {
            return new String[0];
        }
        String trimmed = pathInfo.startsWith("/") ? pathInfo.substring(1) : pathInfo;
        if (trimmed.endsWith("/")) {
            trimmed = trimmed.substring(0, trimmed.length() - 1);
        }
        return trimmed.isEmpty() ? new String[0] : trimmed.split("/");
    }
}
