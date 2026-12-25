package com.splitsphere.service.fairness;

import com.splitsphere.exception.ValidationException;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class FairnessSplitCalculatorTest {

    private final FairnessSplitCalculator calculator = new FairnessSplitCalculator();

    private BigDecimal bd(String val) {
        return new BigDecimal(val);
    }

    @Test
    void daysStayedShouldAllocateProportionallyAndReconcile() {
        List<BigDecimal> shares = calculator.calculate(
                "DAYS_STAYED",
                bd("3000.00"),
                List.of(bd("30"), bd("20"), bd("10"))
        );
        assertEquals(List.of(bd("1500.00"), bd("1000.00"), bd("500.00")), shares);
    }

    @Test
    void customUsageShouldHandleRoundingAndSumExactlyToTotal() {
        List<BigDecimal> shares = calculator.calculate(
                "CUSTOM_USAGE",
                bd("100.00"),
                List.of(bd("10"), bd("10"), bd("10"))
        );
        assertEquals(List.of(bd("33.34"), bd("33.33"), bd("33.33")), shares);
        BigDecimal sum = shares.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        assertEquals(bd("100.00"), sum);
    }

    @Test
    void zeroUsageParticipantShouldReceiveZeroShare() {
        List<BigDecimal> shares = calculator.calculate(
                "DAYS_STAYED",
                bd("1200.00"),
                List.of(bd("15"), bd("0"), bd("15"))
        );
        assertEquals(List.of(bd("600.00"), bd("0.00"), bd("600.00")), shares);
    }

    @Test
    void customUsageShouldSupportFractionalWeights() {
        List<BigDecimal> shares = calculator.calculate(
                "CUSTOM_USAGE",
                bd("2400.00"),
                List.of(bd("120.50"), bd("79.50"), bd("40"))
        );
        BigDecimal sum = shares.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        assertEquals(bd("2400.00"), sum);
        assertEquals(3, shares.size());
    }

    @Test
    void shouldRejectAllZeroWeights() {
        assertThrows(ValidationException.class, () ->
                calculator.calculate("DAYS_STAYED", bd("500.00"), List.of(bd("0"), bd("0"))));
    }

    @Test
    void shouldRejectNegativeUsage() {
        assertThrows(ValidationException.class, () ->
                calculator.calculate("CUSTOM_USAGE", bd("500.00"), List.of(bd("-5"), bd("10"))));
    }

    @Test
    void shouldRejectDaysStayedAbove366() {
        assertThrows(ValidationException.class, () ->
                calculator.calculate("DAYS_STAYED", bd("500.00"), List.of(bd("367"), bd("10"))));
    }

    @Test
    void shouldRejectStandardMethodInFairnessCalculator() {
        assertThrows(ValidationException.class, () ->
                calculator.calculate("EQUAL", bd("500.00"), List.of(bd("1"), bd("1"))));
    }

    @Test
    void shouldRejectNullInputValue() {
        assertThrows(ValidationException.class, () ->
                calculator.calculate("CUSTOM_USAGE", bd("500.00"), Arrays.asList(bd("10"), null)));
    }

    @Test
    void supportsShouldIdentifyFairnessMethodsOnly() {
        assertTrue(calculator.supports("DAYS_STAYED"));
        assertTrue(calculator.supports("custom_usage"));
        assertFalse(calculator.supports("EQUAL"));
        assertFalse(calculator.supports("EXACT"));
        assertFalse(calculator.supports(null));
    }
}
