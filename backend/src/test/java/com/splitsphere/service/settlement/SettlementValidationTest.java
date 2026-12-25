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
    void optimizedWithPairedOffsetsShouldPass() {
        assertDoesNotThrow(() -> SettlementService.validateAllocationSums(
                "OPTIMIZED_SUGGESTION", bd("500.00"), bd("0.00"), bd("500.00"), bd("500.00")));
    }

    @Test
    void optimizedWithDirectOnlyShouldPass() {
        assertDoesNotThrow(() -> SettlementService.validateAllocationSums(
                "OPTIMIZED_SUGGESTION", bd("400.00"), bd("400.00"), bd("0.00"), bd("0.00")));
    }

    @Test
    void optimizedWithMixedDirectAndPairedOffsetsShouldPass() {
        assertDoesNotThrow(() -> SettlementService.validateAllocationSums(
                "OPTIMIZED_SUGGESTION", bd("700.00"), bd("200.00"), bd("500.00"), bd("500.00")));
    }

    @Test
    void optimizedWithUnbalancedOffsetsShouldFail() {
        assertThrows(ValidationException.class, () -> SettlementService.validateAllocationSums(
                "OPTIMIZED_SUGGESTION", bd("500.00"), bd("0.00"), bd("500.00"), bd("300.00")));
    }
}
