package com.splitsphere.service.settlement;

import com.splitsphere.exception.ValidationException;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class SettlementValidationTest {

    private BigDecimal bd(String v) {
        return new BigDecimal(v);
    }

    @Test
    void manualDirectMatchingSumShouldPass() {
        assertDoesNotThrow(() -> SettlementService.validateAllocationSums(
                "MANUAL", bd("600.00"), bd("600.00"), bd("0.00"), bd("0.00")));
    }

    @Test
    void manualDirectMismatchShouldFail() {
        assertThrows(ValidationException.class, () -> SettlementService.validateAllocationSums(
                "MANUAL", bd("600.00"), bd("550.00"), bd("0.00"), bd("0.00")));
    }

    @Test
    void manualWithOffsetRoleShouldFail() {
        assertThrows(ValidationException.class, () -> SettlementService.validateAllocationSums(
                "MANUAL", bd("500.00"), bd("0.00"), bd("500.00"), bd("500.00")));
    }

    @Test
    void optimizedSourceShouldFail() {
        assertThrows(ValidationException.class, () -> SettlementService.validateAllocationSums(
                "OPTIMIZED_SUGGESTION", bd("500.00"), bd("0.00"), bd("500.00"), bd("500.00")));
    }

    @Test
    void optimizedWithDirectOnlyShouldFail() {
        assertThrows(ValidationException.class, () -> SettlementService.validateAllocationSums(
                "OPTIMIZED_SUGGESTION", bd("400.00"), bd("400.00"), bd("0.00"), bd("0.00")));
    }

    @Test
    void optimizedWithMixedDirectAndPairedOffsetsShouldFail() {
        assertThrows(ValidationException.class, () -> SettlementService.validateAllocationSums(
                "OPTIMIZED_SUGGESTION", bd("700.00"), bd("200.00"), bd("500.00"), bd("500.00")));
    }

    @Test
    void manualWithSingleOffsetRoleShouldFail() {
        assertThrows(ValidationException.class, () -> SettlementService.validateAllocationSums(
                "MANUAL", bd("500.00"), bd("0.00"), bd("500.00"), bd("0.00")));
    }

    @Test
    void onlyUpiAndCashAllowedForNewPayments() {
        org.junit.jupiter.api.Assertions.assertEquals("UPI", SettlementService.validateNewPaymentMethod("upi"));
        org.junit.jupiter.api.Assertions.assertEquals("CASH", SettlementService.validateNewPaymentMethod("CASH"));
        assertThrows(ValidationException.class, () -> SettlementService.validateNewPaymentMethod("BANK_TRANSFER"));
        assertThrows(ValidationException.class, () -> SettlementService.validateNewPaymentMethod("OTHER"));
    }

    @Test
    void upiRequiresExactTwelveDigitUtrAndCashIsOptional() {
        org.junit.jupiter.api.Assertions.assertEquals("123456789012",
                SettlementService.validateUtr("UPI", " 123456789012 "));
        assertThrows(ValidationException.class, () -> SettlementService.validateUtr("UPI", null));
        assertThrows(ValidationException.class, () -> SettlementService.validateUtr("UPI", ""));
        assertThrows(ValidationException.class, () -> SettlementService.validateUtr("UPI", "12345678901"));
        assertThrows(ValidationException.class, () -> SettlementService.validateUtr("UPI", "1234567890123"));
        assertThrows(ValidationException.class, () -> SettlementService.validateUtr("UPI", "UTR123456789"));

        org.junit.jupiter.api.Assertions.assertNull(SettlementService.validateUtr("CASH", null));
        org.junit.jupiter.api.Assertions.assertNull(SettlementService.validateUtr("CASH", "   "));
        org.junit.jupiter.api.Assertions.assertEquals("handed over",
                SettlementService.validateUtr("CASH", "handed over"));
    }
}
