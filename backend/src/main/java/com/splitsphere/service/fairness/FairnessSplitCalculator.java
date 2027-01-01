package com.splitsphere.service.fairness;

import com.splitsphere.exception.ValidationException;
import com.splitsphere.service.split.SplitAllocationUtil;

import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Pure M3 fairness-based split calculator for DAYS_STAYED and CUSTOM_USAGE.
 * Reuses SplitAllocationUtil's exact BigDecimal largest-remainder allocation
 * so calculated shares always sum exactly to the expense total.
 */
public class FairnessSplitCalculator {

    public static final Set<String> SUPPORTED_METHODS = Set.of("DAYS_STAYED", "CUSTOM_USAGE");

    public boolean supports(String splitMethod) {
        if (splitMethod == null || splitMethod.isBlank()) {
            return false;
        }
        return SUPPORTED_METHODS.contains(splitMethod.trim().toUpperCase(Locale.ROOT));
    }

    public List<BigDecimal> calculate(
            String splitMethod,
            BigDecimal totalAmount,
            List<BigDecimal> inputValues) {

        if (!supports(splitMethod)) {
            throw new ValidationException(
                    "splitMethod",
                    "UNSUPPORTED_FAIRNESS_METHOD",
                    "Supported fairness split methods are DAYS_STAYED and CUSTOM_USAGE."
            );
        }

        String method = splitMethod.trim().toUpperCase(Locale.ROOT);
        SplitAllocationUtil.validateTotal(totalAmount);
        SplitAllocationUtil.validateParticipants(inputValues);

        BigDecimal totalWeight = BigDecimal.ZERO;
        for (int i = 0; i < inputValues.size(); i++) {
            BigDecimal value = inputValues.get(i);
            if (value == null) {
                throw new ValidationException(
                        "participants[" + i + "].inputValue",
                        "INPUT_VALUE_REQUIRED",
                        "A usage/participation value is required for every participant."
                );
            }
            if (value.compareTo(BigDecimal.ZERO) < 0) {
                throw new ValidationException(
                        "participants[" + i + "].inputValue",
                        "NEGATIVE_INPUT_VALUE",
                        "Fairness input values cannot be negative."
                );
            }
            if (value.scale() > 4 || value.compareTo(new BigDecimal("999999.9999")) > 0) {
                throw new ValidationException(
                        "participants[" + i + "].inputValue",
                        "INVALID_INPUT_PRECISION",
                        "Fairness input value must be at most 999999.9999 with up to 4 decimal places."
                );
            }
            if ("DAYS_STAYED".equals(method) && value.compareTo(new BigDecimal("366")) > 0) {
                throw new ValidationException(
                        "participants[" + i + "].inputValue",
                        "INVALID_DAYS_STAYED",
                        "Days stayed must be between 0 and 366."
                );
            }
            totalWeight = totalWeight.add(value);
        }

        if (totalWeight.compareTo(BigDecimal.ZERO) <= 0) {
            throw new ValidationException(
                    "participants",
                    "INVALID_TOTAL_USAGE",
                    "At least one participant must have a positive usage/days value."
            );
        }

        return SplitAllocationUtil.allocateProportionally(totalAmount, inputValues);
    }
}
