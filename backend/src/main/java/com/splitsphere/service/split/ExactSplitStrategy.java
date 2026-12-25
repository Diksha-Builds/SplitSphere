package com.splitsphere.service.split;

import com.splitsphere.exception.ValidationException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

public class ExactSplitStrategy implements SplitStrategy {

    @Override
    public List<BigDecimal> calculate(
            BigDecimal totalAmount,
            List<BigDecimal> inputValues
    ) {
        SplitAllocationUtil.validateTotal(totalAmount);
        SplitAllocationUtil.validateParticipants(inputValues);

        List<BigDecimal> allocations = new ArrayList<>();
        BigDecimal sum = BigDecimal.ZERO;

        for (int i = 0; i < inputValues.size(); i++) {
            BigDecimal amount = inputValues.get(i);

            if (amount == null || amount.compareTo(BigDecimal.ZERO) < 0) {
                throw new ValidationException(
                        "participants[" + i + "].inputValue",
                        "INVALID_EXACT_AMOUNT",
                        "Each exact share must be zero or greater."
                );
            }

            try {
                amount = amount.setScale(2, RoundingMode.UNNECESSARY);
            } catch (ArithmeticException ex) {
                throw new ValidationException(
                        "participants[" + i + "].inputValue",
                        "INVALID_DECIMAL_PLACES",
                        "Exact shares can have at most two decimal places."
                );
            }

            allocations.add(amount);
            sum = sum.add(amount);
        }

        if (sum.compareTo(totalAmount.setScale(2, RoundingMode.UNNECESSARY)) != 0) {
            throw new ValidationException(
                    "participants",
                    "EXACT_TOTAL_MISMATCH",
                    "The sum of exact shares must equal the expense total."
            );
        }

        return allocations;
    }
}