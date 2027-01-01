
package com.splitsphere.service.split;

import com.splitsphere.exception.ValidationException;

import java.math.BigDecimal;
import java.util.List;

public class PercentageSplitStrategy implements SplitStrategy {

    private static final BigDecimal ONE_HUNDRED = new BigDecimal("100");

    @Override
    public List<BigDecimal> calculate(
            BigDecimal totalAmount,
            List<BigDecimal> inputValues
    ) {
        SplitAllocationUtil.validateTotal(totalAmount);
        SplitAllocationUtil.validateParticipants(inputValues);

        BigDecimal percentageTotal = BigDecimal.ZERO;

        for (int i = 0; i < inputValues.size(); i++) {
            BigDecimal percentage = inputValues.get(i);

            if (percentage == null
                    || percentage.compareTo(BigDecimal.ZERO) < 0
                    || percentage.compareTo(ONE_HUNDRED) > 0) {
                throw new ValidationException(
                        "participants[" + i + "].inputValue",
                        "INVALID_PERCENTAGE",
                        "Each percentage must be between 0 and 100."
                );
            }

            percentageTotal = percentageTotal.add(percentage);
        }

        if (percentageTotal.compareTo(ONE_HUNDRED) != 0) {
            throw new ValidationException(
                    "participants",
                    "PERCENTAGE_TOTAL_MISMATCH",
                    "Participant percentages must add up to exactly 100."
            );
        }

        return SplitAllocationUtil.allocateProportionally(
                totalAmount,
                inputValues
        );
    }
}
