package com.splitsphere.service.split;

import com.splitsphere.exception.ValidationException;

import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;

public class SplitCalculator {

    private final SplitStrategy equalStrategy = new EqualSplitStrategy();
    private final SplitStrategy exactStrategy = new ExactSplitStrategy();
    private final SplitStrategy percentageStrategy = new PercentageSplitStrategy();
    private final SplitStrategy shareStrategy = new ShareSplitStrategy();

    public List<BigDecimal> calculate(
            String splitMethod,
            BigDecimal totalAmount,
            List<BigDecimal> inputValues
    ) {
        if (splitMethod == null || splitMethod.isBlank()) {
            throw new ValidationException(
                    "splitMethod",
                    "SPLIT_METHOD_REQUIRED",
                    "A split method is required."
            );
        }

        String method = splitMethod.trim().toUpperCase(Locale.ROOT);

        SplitStrategy strategy = switch (method) {
            case "EQUAL" -> equalStrategy;
            case "EXACT" -> exactStrategy;
            case "PERCENTAGE" -> percentageStrategy;
            case "SHARE" -> shareStrategy;
            default -> throw new ValidationException(
                    "splitMethod",
                    "UNSUPPORTED_SPLIT_METHOD",
                    "Supported split methods are EQUAL, EXACT, PERCENTAGE and SHARE."
            );
        };

        return strategy.calculate(totalAmount, inputValues);
    }
}