package com.splitsphere.validation;

import com.splitsphere.exception.ValidationException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class InputValidatorTest {

    @Test
    void validateRegister_validInputsPass() {
        assertDoesNotThrow(() ->
                InputValidator.validateRegister("Diksha Dhage", "Diksha@Example.COM", "+91 98765-43210", "Pass1234"));
        assertDoesNotThrow(() ->
                InputValidator.validateRegister("Alisha", "alisha@example.com", null, "abc12345"));
    }

    @Test
    void validateRegister_rejectsWeakPassword() {
        assertThrows(ValidationException.class,
                () -> InputValidator.validateRegister("Diksha", "d@example.com", null, "short1"));
        assertThrows(ValidationException.class,
                () -> InputValidator.validateRegister("Diksha", "d@example.com", null, "onlyletters"));
        assertThrows(ValidationException.class,
                () -> InputValidator.validateRegister("Diksha", "d@example.com", null, "12345678"));
    }

    @Test
    void validateRegister_rejectsInvalidNameEmailOrPhone() {
        assertThrows(ValidationException.class,
                () -> InputValidator.validateRegister("A", "a@example.com", null, "Pass1234"));
        assertThrows(ValidationException.class,
                () -> InputValidator.validateRegister("Diksha", "bad-email", null, "Pass1234"));
        assertThrows(ValidationException.class,
                () -> InputValidator.validateRegister("Diksha", "a@example.com", "123", "Pass1234"));
        assertThrows(ValidationException.class,
                () -> InputValidator.validateRegister("Diksha", "a@example.com", "98765abc10", "Pass1234"));
        assertThrows(ValidationException.class,
                () -> InputValidator.validateRegister("Diksha", "a@example.com", "+ - + -", "Pass1234"));
    }

    @Test
    void normalizeEmailAndInviteCode() {
        assertEquals("diksha@example.com", InputValidator.normalizeEmail("  DIKSHA@Example.Com "));
        assertEquals("AB12CD34", InputValidator.validateAndNormalizeInviteCode("  ab12cd34 "));
        assertThrows(ValidationException.class, () -> InputValidator.validateAndNormalizeInviteCode("AB-12"));
    }

    @Test
    void validateHouseholdInput_enforcesLengthBounds() {
        assertDoesNotThrow(() -> InputValidator.validateHouseholdInput("Flat 302", "Pune, MH"));
        assertThrows(ValidationException.class, () -> InputValidator.validateHouseholdInput("A", null));
        assertThrows(ValidationException.class, () -> InputValidator.validateHouseholdInput("x".repeat(101), null));
        assertThrows(ValidationException.class, () -> InputValidator.validateHouseholdInput("Flat 302", "a".repeat(256)));
    }

    @Test
    void validateInvitationOptions_enforcesBounds() {
        assertDoesNotThrow(() -> InputValidator.validateInvitationOptions(null, null));
        assertDoesNotThrow(() -> InputValidator.validateInvitationOptions(5, 7));
        assertThrows(ValidationException.class, () -> InputValidator.validateInvitationOptions(0, 7));
        assertThrows(ValidationException.class, () -> InputValidator.validateInvitationOptions(5, 0));
        assertThrows(ValidationException.class, () -> InputValidator.validateInvitationOptions(5, 366));
    }

    @Test
    void validateUpiId_requiresValidAndRejectsBlankOrInvalid() {
        assertThrows(ValidationException.class, () -> InputValidator.validateUpiId(null));
        assertThrows(ValidationException.class, () -> InputValidator.validateUpiId("   "));
        assertThrows(ValidationException.class, () -> InputValidator.validateProfileUpdate("Diksha", "d@example.com", null, null));
        assertThrows(ValidationException.class, () -> InputValidator.validateProfileUpdate("Diksha", "d@example.com", null, "   "));
        assertEquals("diksha.dhage@okaxis", InputValidator.validateUpiId("  diksha.dhage@okaxis  "));
        assertEquals("9876543210@ybl", InputValidator.validateUpiId("9876543210@ybl"));
        assertEquals("flat_302-a@ibl", InputValidator.validateUpiId("flat_302-a@ibl"));

        assertThrows(ValidationException.class, () -> InputValidator.validateUpiId("not-a-upi-id"));
        assertThrows(ValidationException.class, () -> InputValidator.validateUpiId("a@ok"));
        assertThrows(ValidationException.class, () -> InputValidator.validateUpiId("user@123"));
        assertThrows(ValidationException.class, () -> InputValidator.validateUpiId("user name@okhdfcbank"));
        assertThrows(ValidationException.class, () -> InputValidator.validateUpiId("u".repeat(95) + "@okaxis"));
    }
}
