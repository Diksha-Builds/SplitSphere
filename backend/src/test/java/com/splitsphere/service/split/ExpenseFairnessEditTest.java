package com.splitsphere.service.split;

import com.splitsphere.exception.ConflictException;
import com.splitsphere.exception.ValidationException;
import com.splitsphere.model.Expense;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ExpenseFairnessEditTest {

    @Test
    void fairnessExpensesAllowDaysStayedAndCustomUsageOnly() {
        assertDoesNotThrow(() ->
                ExpenseService.validateEditSplitMethod(Expense.MODULE_M3_FAIRNESS, "DAYS_STAYED"));
        assertDoesNotThrow(() ->
                ExpenseService.validateEditSplitMethod(Expense.MODULE_M3_FAIRNESS, "CUSTOM_USAGE"));
        assertThrows(ConflictException.class, () ->
                ExpenseService.validateEditSplitMethod(Expense.MODULE_M3_FAIRNESS, "EQUAL"));
        assertThrows(ConflictException.class, () ->
                ExpenseService.validateEditSplitMethod(Expense.MODULE_M3_FAIRNESS, "PERCENTAGE"));
    }

    @Test
    void standardExpensesKeepStandardMethodsOnly() {
        assertDoesNotThrow(() ->
                ExpenseService.validateEditSplitMethod(Expense.MODULE_M2_STANDARD, "EQUAL"));
        assertDoesNotThrow(() ->
                ExpenseService.validateEditSplitMethod(Expense.MODULE_M2_STANDARD, "EXACT"));
        assertDoesNotThrow(() ->
                ExpenseService.validateEditSplitMethod(Expense.MODULE_M2_STANDARD, "PERCENTAGE"));
        assertDoesNotThrow(() ->
                ExpenseService.validateEditSplitMethod(Expense.MODULE_M2_STANDARD, "SHARE"));
        assertThrows(ValidationException.class, () ->
                ExpenseService.validateEditSplitMethod(Expense.MODULE_M2_STANDARD, "DAYS_STAYED"));
        assertThrows(ValidationException.class, () ->
                ExpenseService.validateEditSplitMethod(Expense.MODULE_M2_STANDARD, "CUSTOM_USAGE"));
    }
}
