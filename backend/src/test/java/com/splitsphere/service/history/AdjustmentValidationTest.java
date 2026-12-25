package com.splitsphere.service.history;

import com.splitsphere.exception.ValidationException;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class AdjustmentValidationTest {

    private BigDecimal bd(String v) {
        return new BigDecimal(v);
    }

    @Test
    void positiveAdjustmentWithMatchingSharesShouldPass() {
        assertDoesNotThrow(() -> AdjustmentService.validateAdjustmentTotalAndShares(
                bd("300.00"), List.of(bd("150.00"), bd("150.00"))));
    }

    @Test
    void negativeRefundAdjustmentWithMatchingSharesShouldPass() {
        assertDoesNotThrow(() -> AdjustmentService.validateAdjustmentTotalAndShares(
                bd("-200.00"), List.of(bd("-100.00"), bd("-100.00"))));
    }

    @Test
    void zeroAdjustmentAmountShouldFail() {
        assertThrows(ValidationException.class, () -> AdjustmentService.validateAdjustmentTotalAndShares(
                bd("0.00"), List.of(bd("0.00"))));
    }

    @Test
    void mismatchedShareSumShouldFail() {
        assertThrows(ValidationException.class, () -> AdjustmentService.validateAdjustmentTotalAndShares(
                bd("-200.00"), List.of(bd("-100.00"), bd("-50.00"))));
    }

    @Test
    void invalidDecimalScaleShouldFail() {
        assertThrows(ValidationException.class, () -> AdjustmentService.validateAdjustmentTotalAndShares(
                bd("100.005"), List.of(bd("100.005"))));
    }

    @Test
    void emptyParticipantsShouldFail() {
        assertThrows(ValidationException.class, () -> AdjustmentService.validateAdjustmentTotalAndShares(
                bd("100.00"), List.of()));
    }
}
