package com.splitsphere.service.split;

import com.splitsphere.exception.ValidationException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public final class SplitAllocationUtil {

    private SplitAllocationUtil() {
    }

    public static void validateTotal(BigDecimal totalAmount) {
        if (totalAmount == null || totalAmount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new ValidationException(
                    "totalAmount",
                    "INVALID_TOTAL_AMOUNT",
                    "Expense total must be greater than zero."
            );
        }

        try {
            totalAmount.setScale(2, RoundingMode.UNNECESSARY);
        } catch (ArithmeticException ex) {
            throw new ValidationException(
                    "totalAmount",
                    "INVALID_DECIMAL_PLACES",
                    "Expense total can have at most two decimal places."
            );
        }
    }

    public static void validateParticipants(List<BigDecimal> inputValues) {
        if (inputValues == null || inputValues.isEmpty()) {
            throw new ValidationException(
                    "participants",
                    "PARTICIPANTS_REQUIRED",
                    "At least one participant is required."
            );
        }
    }

    public static List<BigDecimal> allocateProportionally(
            BigDecimal totalAmount,
            List<BigDecimal> weights
    ) {
        validateTotal(totalAmount);
        validateParticipants(weights);

        BigDecimal totalWeight = weights.stream()
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        if (totalWeight.compareTo(BigDecimal.ZERO) <= 0) {
            throw new ValidationException(
                    "participants",
                    "INVALID_WEIGHTS",
                    "The total participant weight must be greater than zero."
            );
        }

        long totalCents = totalAmount
                .setScale(2, RoundingMode.UNNECESSARY)
                .movePointRight(2)
                .longValueExact();

        List<BigDecimal> allocations = new ArrayList<>();
        List<Remainder> remainders = new ArrayList<>();

        long allocatedCents = 0;

        for (int i = 0; i < weights.size(); i++) {
            BigDecimal exactCents = BigDecimal.valueOf(totalCents)
                    .multiply(weights.get(i))
                    .divide(totalWeight, 20, RoundingMode.DOWN);

            long wholeCents = exactCents
                    .setScale(0, RoundingMode.DOWN)
                    .longValueExact();

            BigDecimal fractionalCents = exactCents
                    .subtract(BigDecimal.valueOf(wholeCents));

            allocations.add(BigDecimal.valueOf(wholeCents, 2));
            remainders.add(new Remainder(i, fractionalCents));

            allocatedCents += wholeCents;
        }

        long remainingCents = totalCents - allocatedCents;

        remainders.sort(
                Comparator.comparing(Remainder::fraction)
                        .reversed()
                        .thenComparingInt(Remainder::index)
        );

        for (int i = 0; i < remainingCents; i++) {
            int participantIndex = remainders.get(i).index();

            allocations.set(
                    participantIndex,
                    allocations.get(participantIndex).add(new BigDecimal("0.01"))
            );
        }

        return allocations;
    }

    private record Remainder(int index, BigDecimal fraction) {
    }
}