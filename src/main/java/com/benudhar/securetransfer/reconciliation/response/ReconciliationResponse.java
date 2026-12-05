package com.benudhar.securetransfer.reconciliation.response;

import com.benudhar.securetransfer.reconciliation.entity.ReconciliationRun;

import java.math.BigDecimal;
import java.time.Instant;

public record ReconciliationResponse(
        Long runId,
        Instant ranAt,
        ReconciliationStatus status,
        BigDecimal totalDebits,
        BigDecimal totalCredits,
        int unbalancedTransfers,
        int missingLedgerTransfers,
        int accountMismatches) {

    public static ReconciliationResponse from(ReconciliationRun r) {
        return new ReconciliationResponse(
                r.getId(), r.getRanAt(), r.getStatus(),
                r.getTotalDebits(), r.getTotalCredits(),
                r.getUnbalancedTransfers(), r.getMissingLedgerTransfers(),
                r.getAccountMismatches());
    }
}