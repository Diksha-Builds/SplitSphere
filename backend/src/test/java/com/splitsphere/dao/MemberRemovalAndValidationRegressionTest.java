package com.splitsphere.dao;

import com.splitsphere.dao.HouseholdMemberDao.MemberOutstandingSummary;
import com.splitsphere.validation.InputValidator;
import com.splitsphere.exception.ValidationException;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MemberRemovalAndValidationRegressionTest {

    @Test
    void outstandingSummaryFlagsUnsettledObligations() {
        MemberOutstandingSummary cleared = new MemberOutstandingSummary(
                new BigDecimal("0.00"), new BigDecimal("0.00"), new BigDecimal("0.00"), 0, 0);
        assertFalse(cleared.hasUnsettledObligations());

        MemberOutstandingSummary owes = new MemberOutstandingSummary(
                new BigDecimal("450.00"), new BigDecimal("0.00"), new BigDecimal("-450.00"), 0, 0);
        assertTrue(owes.hasUnsettledObligations());

        MemberOutstandingSummary owed = new MemberOutstandingSummary(
                new BigDecimal("0.00"), new BigDecimal("300.00"), new BigDecimal("300.00"), 0, 0);
        assertTrue(owed.hasUnsettledObligations());

        MemberOutstandingSummary pendingSettlement = new MemberOutstandingSummary(
                new BigDecimal("0.00"), new BigDecimal("0.00"), new BigDecimal("0.00"), 1, 0);
        assertTrue(pendingSettlement.hasUnsettledObligations());
    }

    @Test
    void registerRejectsShortPasswordsWithFieldSpecificError() {
        ValidationException ex = assertThrows(ValidationException.class,
                () -> InputValidator.validateRegister("Rohan Kulkarni", "rohan@example.com", "9876543210", "abc12"));
        assertTrue(ex.getErrors().stream()
                .anyMatch(e -> "password".equals(e.getField()) && "WEAK_PASSWORD".equals(e.getCode())));
    }

    @Test
    void profileUpdateValidatesNameEmailAndPhone() {
        InputValidator.validateProfileUpdate("Alisha Patel", "alisha@example.com", "9876543210", "alisha@okaxis");
        ValidationException ex = assertThrows(ValidationException.class,
                () -> InputValidator.validateProfileUpdate("A", "not-an-email", "12"));
        assertEquals(4, ex.getErrors().size());
    }
}
