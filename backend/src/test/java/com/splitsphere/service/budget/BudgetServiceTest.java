package com.splitsphere.service.budget;

import com.splitsphere.exception.ValidationException;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;

class BudgetServiceTest {

    private BigDecimal bd(String v) {
        return new BigDecimal(v);
    }

    @Test
    void underBudgetShouldComputeUtilizationAndRemaining() {
        BudgetService.BudgetMetrics m = BudgetService.evaluateMetrics(bd("10000.00"), bd("2500.00"), false);
        assertFalse(m.exceeded());
        assertFalse(m.shouldTriggerAlert());
        assertFalse(m.shouldResetEvent());
        assertEquals(bd("7500.00"), m.remainingAmount());
        assertEquals(bd("0.00"), m.exceededAmount());
        assertEquals(bd("25.00"), m.utilizationPercent());
    }

    @Test
    void exactBudgetLimitShouldNotBeExceeded() {
        BudgetService.BudgetMetrics m = BudgetService.evaluateMetrics(bd("10000.00"), bd("10000.00"), false);
        assertFalse(m.exceeded());
        assertFalse(m.shouldTriggerAlert());
        assertEquals(bd("0.00"), m.remainingAmount());
        assertEquals(bd("100.00"), m.utilizationPercent());
    }

    @Test
    void crossingBudgetShouldTriggerAlertOnceAndSuppressDuplicates() {
        BudgetService.BudgetMetrics firstCross = BudgetService.evaluateMetrics(bd("10000.00"), bd("10500.00"), false);
        assertTrue(firstCross.exceeded());
        assertTrue(firstCross.shouldTriggerAlert());
        assertEquals(bd("500.00"), firstCross.exceededAmount());
        assertEquals(bd("105.00"), firstCross.utilizationPercent());

        // Still exceeded while alert event is already active -> do NOT send duplicate alert
        BudgetService.BudgetMetrics stillOver = BudgetService.evaluateMetrics(bd("10000.00"), bd("12000.00"), true);
        assertTrue(stillOver.exceeded());
        assertFalse(stillOver.shouldTriggerAlert());
        assertFalse(stillOver.shouldResetEvent());
    }

    @Test
    void droppingBackWithinBudgetShouldResetEventFlag() {
        BudgetService.BudgetMetrics reset = BudgetService.evaluateMetrics(bd("10000.00"), bd("9500.00"), true);
        assertFalse(reset.exceeded());
        assertFalse(reset.shouldTriggerAlert());
        assertTrue(reset.shouldResetEvent());
    }

    @Test
    void noBudgetSetShouldNotTriggerAlerts() {
        BudgetService.BudgetMetrics m = BudgetService.evaluateMetrics(null, bd("5000.00"), false);
        assertFalse(m.exceeded());
        assertFalse(m.shouldTriggerAlert());
        assertNull(m.utilizationPercent());
    }

    @Test
    void validatePeriodShouldRejectInvalidYearOrMonth() {
        assertDoesNotThrow(() -> BudgetService.validatePeriod(2026, 12));
        assertThrows(ValidationException.class, () -> BudgetService.validatePeriod(2023, 12));
        assertThrows(ValidationException.class, () -> BudgetService.validatePeriod(2026, 0));
        assertThrows(ValidationException.class, () -> BudgetService.validatePeriod(2026, 13));
    }
}
