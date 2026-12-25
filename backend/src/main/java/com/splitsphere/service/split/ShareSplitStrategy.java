package com.splitsphere.service.split;

import com.splitsphere.exception.ValidationException;

import java.math.BigDecimal;
import java.util.List;

public class ShareSplitStrategy implements SplitStrategy {

    @Override
    public List<BigDecimal> calculate(
            BigDecimal totalAmount,
            List<BigDecimal> inputValues
    ) {
        SplitAllocationUtil.validateTotal(totalAmount);
        SplitAllocationUtil.validateParticipants(inputValues);

        for (int i = 0; i < inputValues.size(); i++) {
            BigDecimal shares = inputValues.get(i);

            if (shares == null || shares.compareTo(BigDecimal.ZERO) <= 0) {
                throw new ValidationException(
                        "participants[" + i + "].inputValue",
                        "INVALID_SHARE",
                        "Each participant must have a share value greater than zero."
                );
            }
        }

        return SplitAllocationUtil.allocateProportionally(
                totalAmount,
                inputValues
        );
    }
}