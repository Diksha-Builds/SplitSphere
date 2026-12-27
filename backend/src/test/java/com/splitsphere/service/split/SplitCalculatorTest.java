package com.splitsphere.service.split;

import com.splitsphere.exception.ValidationException;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SplitCalculatorTest {

    private final SplitCalculator calculator = new SplitCalculator();

    private BigDecimal amount(String value) {
        return new BigDecimal(value);
    }

    @Test
    void equalSplitShouldDistributeRemainderCorrectly() {
        List<BigDecimal> result = calculator.calculate(
                "EQUAL",
                amount("100.00"),
                List.of(BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ONE)
        );

        assertEquals(
                List.of(amount("33.34"), amount("33.33"), amount("33.33")),
                result
        );
    }

    @Test
    void exactSplitShouldPreserveProvidedAmounts() {
        List<BigDecimal> result = calculator.calculate(
                "EXACT",
                amount("1500.00"),
                List.of(amount("500.00"), amount("600.00"), amount("400.00"))
        );

        assertEquals(
                List.of(amount("500.00"), amount("600.00"), amount("400.00")),
                result
        );
    }

    @Test
    void exactSplitShouldRejectIncorrectTotal() {
        assertThrows(
                ValidationException.class,
                () -> calculator.calculate(
                        "EXACT",
                        amount("100.00"),
                        List.of(amount("40.00"), amount("50.00"))
                )
        );
    }

    @Test
    void percentageSplitShouldAllocateCorrectly() {
        List<BigDecimal> result = calculator.calculate(
                "PERCENTAGE",
                amount("1000.00"),
                List.of(amount("50"), amount("30"), amount("20"))
        );

        assertEquals(
                List.of(amount("500.00"), amount("300.00"), amount("200.00")),
                result
        );
    }

    @Test
    void percentageSplitShouldRejectTotalOtherThan100() {
        assertThrows(
                ValidationException.class,
                () -> calculator.calculate(
                        "PERCENTAGE",
                        amount("1000.00"),
                        List.of(amount("50"), amount("30"))
                )
        );
    }

    @Test
    void shareSplitShouldAllocateProportionally() {
        List<BigDecimal> result = calculator.calculate(
                "SHARE",
                amount("100.00"),
                List.of(amount("1"), amount("2"), amount("3"))
        );

        assertEquals(
                List.of(amount("16.67"), amount("33.33"), amount("50.00")),
                result
        );
    }

    @Test
    void allSplitMethodsShouldReconcileToExpenseTotal() {
        List<List<BigDecimal>> results = List.of(
                calculator.calculate("EQUAL", amount("100.00"),
                        List.of(BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ONE)),
                calculator.calculate("EXACT", amount("100.00"),
                        List.of(amount("20"), amount("30"), amount("50"))),
                calculator.calculate("PERCENTAGE", amount("100.00"),
                        List.of(amount("20"), amount("30"), amount("50"))),
                calculator.calculate("SHARE", amount("100.00"),
                        List.of(amount("2"), amount("3"), amount("5")))
        );

        for (List<BigDecimal> allocations : results) {
            BigDecimal sum = allocations.stream()
                    .reduce(BigDecimal.ZERO, BigDecimal::add);

            assertEquals(amount("100.00"), sum);
        }
    }

    @Test
    void shouldRejectZeroExpenseTotal() {
        assertThrows(
                ValidationException.class,
                () -> calculator.calculate(
                        "EQUAL",
                        amount("0.00"),
                        List.of(BigDecimal.ONE, BigDecimal.ONE)
                )
        );
    }

    @Test
    void shouldRejectUnsupportedSplitMethod() {
        assertThrows(
                ValidationException.class,
                () -> calculator.calculate(
                        "DAYS_STAYED",
                        amount("100.00"),
                        List.of(BigDecimal.ONE, BigDecimal.ONE)
                )
        );
    }

    @Test
    void shouldRejectEmptyParticipants() {
        assertThrows(
                ValidationException.class,
                () -> calculator.calculate(
                        "EQUAL",
                        amount("100.00"),
                        List.of()
                )
        );
    }
}