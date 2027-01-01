package com.splitsphere.service.split;

import com.splitsphere.dto.ExpenseDtos;
import com.splitsphere.model.Expense;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.Timestamp;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class ExpenseDtoMappingTest {

    @Test
    void toExpenseListItemIncludesPaidByNameAndExpenseType() {
        Expense e = new Expense();
        e.setExpenseId(42);
        e.setHouseholdId(7);
        e.setExpenseType(Expense.TYPE_ADJUSTMENT);
        e.setReferenceExpenseId(10);
        e.setDescription("Late electricity charge");
        e.setCategory("ELECTRICITY");
        e.setTotalAmount(new BigDecimal("250.00"));
        e.setPaidBy(2);
        e.setPaidByName("Priya Sharma");
        e.setCreatedBy(1);
        e.setCreatedByName("Rohan Kulkarni");
        e.setSplitModule(Expense.MODULE_M3_FAIRNESS);
        e.setSplitMethod("CUSTOM_USAGE");
        e.setCriterionId(3);
        e.setCriterionName("Sub-meter");
        e.setUnitLabel("kWh");
        e.setExpenseDate(Date.valueOf("2026-12-20"));
        e.setNotes("Correction");
        e.setDeleted(false);
        e.setCreatedAt(Timestamp.valueOf("2026-12-21 10:15:00"));

        ExpenseDtos.ExpenseListItem item = ExpenseService.toExpenseListItem(e, List.of());

        assertEquals(42, item.expenseId);
        assertEquals(7, item.householdId);
        assertEquals("ADJUSTMENT", item.expenseType);
        assertEquals(10, item.referenceExpenseId);
        assertEquals("Priya Sharma", item.paidByName);
        assertEquals("Rohan Kulkarni", item.createdByName);
        assertEquals("Sub-meter", item.criterionName);
        assertEquals("kWh", item.unitLabel);
        assertFalse(item.isDeleted);
    }
}
