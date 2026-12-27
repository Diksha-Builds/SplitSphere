package com.splitsphere.service.optimize;

import com.splitsphere.dto.OptimizationDtos;
import com.splitsphere.dto.SettlementDtos;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class TransactionOptimizerTest {

    private final TransactionOptimizer optimizer = new TransactionOptimizer();

    private SettlementDtos.OpenSplitObligation split(
            int splitId, int debtorId, String debtor, int creditorId, String creditor, String available) {
        SettlementDtos.OpenSplitObligation o = new SettlementDtos.OpenSplitObligation();
        o.splitId = splitId;
        o.expenseId = splitId;
        o.description = "Expense " + splitId;
        o.expenseDate = "2026-12-20";
        o.debtorUserId = debtorId;
        o.debtorName = debtor;
        o.creditorUserId = creditorId;
        o.creditorName = creditor;
        o.originalShare = new BigDecimal(available);
        o.verifiedAllocated = new BigDecimal("0.00");
        o.unverifiedAllocated = new BigDecimal("0.00");
        o.remainingAvailableToAllocate = new BigDecimal(available);
        o.officialOutstanding = new BigDecimal(available);
        return o;
    }

    @Test
    void chainDebtShouldReduceTwoTransfersToOne() {
        // A owes B 500, B owes C 500 -> A pays C 500
        List<SettlementDtos.OpenSplitObligation> splits = List.of(
                split(1, 1, "A", 2, "B", "500.00"),
                split(2, 2, "B", 3, "C", "500.00")
        );

        OptimizationDtos.OptimizationResponse resp = optimizer.optimize(splits);
        assertTrue(resp.zeroSumVerified);
        assertEquals(2, resp.rawTransactionCount);
        assertEquals(1, resp.optimizedTransactionCount);
        assertEquals(1, resp.transactionsSaved);

        OptimizationDtos.OptimizedTransfer t = resp.optimizedTransfers.get(0);
        assertEquals(1, t.fromUserId);
        assertEquals(3, t.toUserId);
        assertEquals(new BigDecimal("500.00"), t.suggestedAmount);
        assertEquals(2, t.suggestedAllocations.size());
    }

    @Test
    void circularDebtShouldEliminateAllTransfers() {
        // A->B 300, B->C 300, C->A 300
        List<SettlementDtos.OpenSplitObligation> splits = List.of(
                split(1, 1, "A", 2, "B", "300.00"),
                split(2, 2, "B", 3, "C", "300.00"),
                split(3, 3, "C", 1, "A", "300.00")
        );

        OptimizationDtos.OptimizationResponse resp = optimizer.optimize(splits);
        assertTrue(resp.zeroSumVerified);
        assertEquals(3, resp.rawTransactionCount);
        assertEquals(0, resp.optimizedTransactionCount);
        assertEquals(3, resp.transactionsSaved);
    }

    @Test
    void emptyObligationsShouldReturnEmptyVerifiedResult() {
        OptimizationDtos.OptimizationResponse resp = optimizer.optimize(List.of());
        assertTrue(resp.zeroSumVerified);
        assertEquals(0, resp.rawTransactionCount);
        assertEquals(0, resp.optimizedTransactionCount);
        assertTrue(resp.optimizedTransfers.isEmpty());
    }

    @Test
    void mixedDirectAndOffsetShouldNotDoubleCountAnySplit() {
        // A->B 500, A->C 200, B->C 500 => A owes C 700 (200 direct + 500 offset)
        List<SettlementDtos.OpenSplitObligation> splits = List.of(
                split(1, 1, "A", 2, "B", "500.00"),
                split(2, 1, "A", 3, "C", "200.00"),
                split(3, 2, "B", 3, "C", "500.00")
        );

        OptimizationDtos.OptimizationResponse resp = optimizer.optimize(splits);
        assertTrue(resp.zeroSumVerified);
        assertEquals(1, resp.optimizedTransactionCount);
        OptimizationDtos.OptimizedTransfer t = resp.optimizedTransfers.get(0);
        assertEquals(new BigDecimal("700.00"), t.suggestedAmount);

        BigDecimal directSum = BigDecimal.ZERO;
        BigDecimal debtorOffsetSum = BigDecimal.ZERO;
        BigDecimal creditorOffsetSum = BigDecimal.ZERO;
        for (OptimizationDtos.SuggestedAllocation a : t.suggestedAllocations) {
            switch (a.allocationRole) {
                case "DIRECT" -> directSum = directSum.add(a.allocatedAmount);
                case "DEBTOR_OFFSET" -> debtorOffsetSum = debtorOffsetSum.add(a.allocatedAmount);
                case "CREDITOR_OFFSET" -> creditorOffsetSum = creditorOffsetSum.add(a.allocatedAmount);
                default -> fail("Unexpected role: " + a.allocationRole);
            }
        }
        assertEquals(new BigDecimal("200.00"), directSum);
        assertEquals(new BigDecimal("500.00"), debtorOffsetSum);
        assertEquals(new BigDecimal("500.00"), creditorOffsetSum);
    }

    @Test
    void multiPartyTransfersShouldConserveTotalBalances() {
        List<SettlementDtos.OpenSplitObligation> splits = List.of(
                split(1, 2, "B", 1, "A", "333.34"),
                split(2, 3, "C", 1, "A", "333.33"),
                split(3, 4, "D", 2, "B", "200.00"),
                split(4, 3, "C", 4, "D", "150.50")
        );

        OptimizationDtos.OptimizationResponse resp = optimizer.optimize(splits);
        assertTrue(resp.zeroSumVerified);
        assertTrue(resp.optimizedTransactionCount <= 3); // At most n - 1 transfers for 4 members

        BigDecimal sumBalances = resp.netBalances.stream()
                .map(b -> b.netBalance)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        assertEquals(new BigDecimal("0.00"), sumBalances);
    }
}
