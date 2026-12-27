package com.splitsphere.service.split;

import java.math.BigDecimal;
import java.util.List;

public interface SplitStrategy {

    List<BigDecimal> calculate(
            BigDecimal totalAmount,
            List<BigDecimal> inputValues
    );
}