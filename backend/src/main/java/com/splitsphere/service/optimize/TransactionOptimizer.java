package com.splitsphere.service.optimize;

import com.splitsphere.dto.OptimizationDtos;
import com.splitsphere.dto.SettlementDtos;
import com.splitsphere.model.SettlementAllocation;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;

/**
 * Pure M5 Greedy Minimum-Cash-Flow heuristic optimizer using BigDecimal and max-heaps.
 * Runs in O(n log n) time, verifies zero-sum conservation, and guarantees at most n - 1
 * transfers while never creating or executing settlements automatically.
 */
public class TransactionOptimizer {

    private static final BigDecimal ZERO = new BigDecimal("0.00");
    public static final String ALGORITHM = "GREEDY_MIN_CASH_FLOW_MAX_HEAP";
    public static final String HEURISTIC_NOTE =
            "Greedy PriorityQueue heuristic runs in O(n log n) and guarantees at most n - 1 transfers, "
          + "though exact global minimum is NP-hard and not guaranteed in all cases.";

    public OptimizationDtos.OptimizationResponse optimize(
            List<SettlementDtos.OpenSplitObligation> openSplits) {

        Map<Integer, String> userNames = new HashMap<>();
        Map<Integer, BigDecimal> netBalances = new LinkedHashMap<>();
        Map<String, BigDecimal> pairwiseRaw = new LinkedHashMap<>();

        // Working pools for building proposed split-level allocations
        Map<Integer, Deque<SplitPoolEntry>> debtorPools = new HashMap<>();
        Map<Integer, Deque<SplitPoolEntry>> creditorPools = new HashMap<>();

        for (SettlementDtos.OpenSplitObligation split : openSplits) {
            BigDecimal available = split.remainingAvailableToAllocate == null
                    ? ZERO
                    : split.remainingAvailableToAllocate.setScale(2, RoundingMode.HALF_UP);
            if (available.compareTo(BigDecimal.ZERO) <= 0) {
                continue;
            }
            if (split.debtorUserId == split.creditorUserId) {
                continue;
            }

            userNames.putIfAbsent(split.debtorUserId, split.debtorName);
            userNames.putIfAbsent(split.creditorUserId, split.creditorName);

            netBalances.merge(split.debtorUserId, available.negate(), BigDecimal::add);
            netBalances.merge(split.creditorUserId, available, BigDecimal::add);

            String pairKey = split.debtorUserId + "->" + split.creditorUserId;
            pairwiseRaw.merge(pairKey, available, BigDecimal::add);

            debtorPools.computeIfAbsent(split.debtorUserId, k -> new ArrayDeque<>())
                    .addLast(new SplitPoolEntry(split.splitId, split.debtorUserId, split.creditorUserId, available));
            creditorPools.computeIfAbsent(split.creditorUserId, k -> new ArrayDeque<>())
                    .addLast(new SplitPoolEntry(split.splitId, split.debtorUserId, split.creditorUserId, available));
        }

        // Build raw (unoptimized) pairwise transfers
        List<OptimizationDtos.RawTransfer> rawTransfers = new ArrayList<>();
        for (Map.Entry<String, BigDecimal> entry : pairwiseRaw.entrySet()) {
            BigDecimal amt = entry.getValue().setScale(2, RoundingMode.HALF_UP);
            if (amt.compareTo(BigDecimal.ZERO) <= 0) {
                continue;
            }
            String[] ids = entry.getKey().split("->");
            int fromId = Integer.parseInt(ids[0]);
            int toId = Integer.parseInt(ids[1]);
            rawTransfers.add(new OptimizationDtos.RawTransfer(
                    fromId, userNames.get(fromId), toId, userNames.get(toId), amt));
        }

        // Verify zero-sum invariant
        BigDecimal totalSum = ZERO;
        List<OptimizationDtos.MemberNetBalance> balanceList = new ArrayList<>();
        List<Map.Entry<Integer, BigDecimal>> sortedEntries = new ArrayList<>(netBalances.entrySet());
        sortedEntries.sort(Comparator.comparingInt(Map.Entry::getKey));

        for (Map.Entry<Integer, BigDecimal> e : sortedEntries) {
            BigDecimal bal = e.getValue().setScale(2, RoundingMode.HALF_UP);
            totalSum = totalSum.add(bal);
            balanceList.add(new OptimizationDtos.MemberNetBalance(
                    e.getKey(), userNames.get(e.getKey()), bal));
        }
        boolean zeroSumVerified = totalSum.compareTo(ZERO) == 0;

        // Build max-heaps for creditors (largest positive first) and debtors (largest owed first)
        Comparator<BalanceNode> maxAmountThenId = Comparator
                .comparing(BalanceNode::amount).reversed()
                .thenComparingInt(BalanceNode::userId);

        PriorityQueue<BalanceNode> creditors = new PriorityQueue<>(maxAmountThenId);
        PriorityQueue<BalanceNode> debtors = new PriorityQueue<>(maxAmountThenId);

        for (Map.Entry<Integer, BigDecimal> e : sortedEntries) {
            BigDecimal bal = e.getValue().setScale(2, RoundingMode.HALF_UP);
            if (bal.compareTo(BigDecimal.ZERO) > 0) {
                creditors.add(new BalanceNode(e.getKey(), bal));
            } else if (bal.compareTo(BigDecimal.ZERO) < 0) {
                debtors.add(new BalanceNode(e.getKey(), bal.abs()));
            }
        }

        List<OptimizationDtos.OptimizedTransfer> optimizedTransfers = new ArrayList<>();
        while (!creditors.isEmpty() && !debtors.isEmpty()) {
            BalanceNode creditor = creditors.poll();
            BalanceNode debtor = debtors.poll();

            BigDecimal transferAmt = creditor.amount().min(debtor.amount()).setScale(2, RoundingMode.HALF_UP);
            if (transferAmt.compareTo(BigDecimal.ZERO) > 0) {
                List<OptimizationDtos.SuggestedAllocation> suggested = buildSuggestedAllocations(
                        debtor.userId(),
                        creditor.userId(),
                        transferAmt,
                        debtorPools.getOrDefault(debtor.userId(), new ArrayDeque<>()),
                        creditorPools.getOrDefault(creditor.userId(), new ArrayDeque<>())
                );
                optimizedTransfers.add(new OptimizationDtos.OptimizedTransfer(
                        debtor.userId(),
                        userNames.get(debtor.userId()),
                        creditor.userId(),
                        userNames.get(creditor.userId()),
                        transferAmt,
                        suggested
                ));
            }

            BigDecimal credRem = creditor.amount().subtract(transferAmt).setScale(2, RoundingMode.HALF_UP);
            BigDecimal debtRem = debtor.amount().subtract(transferAmt).setScale(2, RoundingMode.HALF_UP);
            if (credRem.compareTo(BigDecimal.ZERO) > 0) {
                creditors.add(new BalanceNode(creditor.userId(), credRem));
            }
            if (debtRem.compareTo(BigDecimal.ZERO) > 0) {
                debtors.add(new BalanceNode(debtor.userId(), debtRem));
            }
        }

        int rawCount = rawTransfers.size();
        int optCount = optimizedTransfers.size();

        OptimizationDtos.OptimizationResponse response = new OptimizationDtos.OptimizationResponse();
        response.algorithm = ALGORITHM;
        response.zeroSumVerified = zeroSumVerified;
        response.rawTransactionCount = rawCount;
        response.optimizedTransactionCount = optCount;
        response.transactionsSaved = Math.max(0, rawCount - optCount);
        response.heuristicNote = HEURISTIC_NOTE;
        response.netBalances = balanceList;
        response.rawTransfers = rawTransfers;
        response.optimizedTransfers = optimizedTransfers;
        return response;
    }

    private List<OptimizationDtos.SuggestedAllocation> buildSuggestedAllocations(
            int debtorId,
            int creditorId,
            BigDecimal transferAmt,
            Deque<SplitPoolEntry> debtorPool,
            Deque<SplitPoolEntry> creditorPool) {

        List<OptimizationDtos.SuggestedAllocation> result = new ArrayList<>();
        BigDecimal left = transferAmt;

        // 1. Consume direct debtor -> creditor splits first (avoids double-counting any split)
        for (SplitPoolEntry entry : debtorPool) {
            if (left.compareTo(BigDecimal.ZERO) <= 0) {
                break;
            }
            if (entry.creditorUserId == creditorId && entry.remaining.compareTo(BigDecimal.ZERO) > 0) {
                BigDecimal take = entry.remaining.min(left).setScale(2, RoundingMode.HALF_UP);
                entry.remaining = entry.remaining.subtract(take);
                decrementPoolEntry(creditorPool, entry.splitId, take);
                result.add(new OptimizationDtos.SuggestedAllocation(
                        entry.splitId, SettlementAllocation.ROLE_DIRECT, take));
                left = left.subtract(take);
            }
        }

        if (left.compareTo(BigDecimal.ZERO) <= 0) {
            return result;
        }

        // 2. For any remaining amount, build paired DEBTOR_OFFSET + CREDITOR_OFFSET allocations
        //    excluding direct debtor -> creditor splits already consumed above.
        BigDecimal dLeft = left;
        for (SplitPoolEntry entry : debtorPool) {
            if (dLeft.compareTo(BigDecimal.ZERO) <= 0) {
                break;
            }
            if (entry.creditorUserId != creditorId && entry.remaining.compareTo(BigDecimal.ZERO) > 0) {
                BigDecimal take = entry.remaining.min(dLeft).setScale(2, RoundingMode.HALF_UP);
                entry.remaining = entry.remaining.subtract(take);
                result.add(new OptimizationDtos.SuggestedAllocation(
                        entry.splitId, SettlementAllocation.ROLE_DEBTOR_OFFSET, take));
                dLeft = dLeft.subtract(take);
            }
        }

        BigDecimal cLeft = left;
        for (SplitPoolEntry entry : creditorPool) {
            if (cLeft.compareTo(BigDecimal.ZERO) <= 0) {
                break;
            }
            if (entry.debtorUserId != debtorId && entry.remaining.compareTo(BigDecimal.ZERO) > 0) {
                BigDecimal take = entry.remaining.min(cLeft).setScale(2, RoundingMode.HALF_UP);
                entry.remaining = entry.remaining.subtract(take);
                result.add(new OptimizationDtos.SuggestedAllocation(
                        entry.splitId, SettlementAllocation.ROLE_CREDITOR_OFFSET, take));
                cLeft = cLeft.subtract(take);
            }
        }

        return result;
    }

    private void decrementPoolEntry(Deque<SplitPoolEntry> pool, int splitId, BigDecimal amount) {
        for (SplitPoolEntry entry : pool) {
            if (entry.splitId == splitId) {
                entry.remaining = entry.remaining.subtract(amount).max(ZERO);
                return;
            }
        }
    }

    private record BalanceNode(int userId, BigDecimal amount) {
    }

    private static class SplitPoolEntry {
        final int splitId;
        final int debtorUserId;
        final int creditorUserId;
        BigDecimal remaining;

        SplitPoolEntry(int splitId, int debtorUserId, int creditorUserId, BigDecimal remaining) {
            this.splitId = splitId;
            this.debtorUserId = debtorUserId;
            this.creditorUserId = creditorUserId;
            this.remaining = remaining;
        }
    }
}
