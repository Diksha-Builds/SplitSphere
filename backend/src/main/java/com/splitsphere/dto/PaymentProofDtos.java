package com.splitsphere.dto;

import java.sql.Timestamp;

public final class PaymentProofDtos {

    private PaymentProofDtos() {
    }

    public static class ProofResponse {
        public int proofId;
        public int settlementId;
        public int uploadedBy;
        public int versionNo;
        public String originalFilename;
        public String mimeType;
        public long fileSizeBytes;
        public String reviewStatus;
        public Integer reviewedBy;
        public String reviewNote;
        public Timestamp reviewedAt;
        public Timestamp uploadedAt;
        public String fileUrl;
    }
}
