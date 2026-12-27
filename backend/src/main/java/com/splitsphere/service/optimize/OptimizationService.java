package com.splitsphere.service.optimize;

import com.splitsphere.config.DBConnection;
import com.splitsphere.dao.SettlementAllocationDao;
import com.splitsphere.dto.OptimizationDtos;
import com.splitsphere.dto.SettlementDtos;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;

/**
 * Read-only M5 service that computes dynamic open obligations from MySQL
 * and runs TransactionOptimizer without modifying any records.
 */
public class OptimizationService {

    private final SettlementAllocationDao allocationDao = new SettlementAllocationDao();
    private final TransactionOptimizer optimizer = new TransactionOptimizer();

    public OptimizationDtos.OptimizationResponse getOptimization(int householdId) throws SQLException {
        try (Connection conn = DBConnection.getConnection()) {
            List<SettlementDtos.OpenSplitObligation> openSplits =
                    allocationDao.findObligationSplits(conn, householdId);
            return optimizer.optimize(openSplits);
        }
    }
}
