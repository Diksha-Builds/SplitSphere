package com.splitsphere.service.split;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;

public class EqualSplitStrategy implements SplitStrategy {

    @Override
    public List<BigDecimal> calculate(
            BigDecimal totalAmount,
            List<BigDecimal> inputValues
    ) {
        SplitAllocationUtil.validateTotal(totalAmount);
        SplitAllocationUtil.validateParticipants(inputValues);

        return SplitAllocationUtil.allocateProportionally(
                totalAmount,
                Collections.nCopies(inputValues.size(), BigDecimal.ONE)
        );
    }
}