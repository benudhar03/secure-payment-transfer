package com.benudhar.securetransfer.reconciliation.entity;

import com.benudhar.securetransfer.reconciliation.response.ReconciliationStatus;
import jakarta.persistence.*;
import lombok.Getter;
import org.hibernate.annotations.Immutable;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Getter
@Immutable
@Table(name = "reconciliation_runs")
public class ReconciliationRun {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "ran_at", nullable = false, updatable = false)
    private Instant ranAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false, length = 10)
    private ReconciliationStatus status;

    @Column(name = "total_debits", nullable = false, updatable = false, precision = 19, scale = 4)
    private BigDecimal totalDebits;

    @Column(name = "total_credits", nullable = false, updatable = false, precision = 19, scale = 4)
    private BigDecimal totalCredits;

    @Column(name = "unbalanced_transfers", nullable = false, updatable = false)
    private int unbalancedTransfers;

    @Column(name = "missing_ledger_transfers", nullable = false, updatable = false)
    private int missingLedgerTransfers;

    @Column(name = "account_mismatches", nullable = false, updatable = false)
    private int accountMismatches;

    protected ReconciliationRun() {}

    public ReconciliationRun(BigDecimal totalDebits, BigDecimal totalCredits,
                             int unbalancedTransfers, int missingLedgerTransfers,
                             int accountMismatches) {
        this.ranAt = Instant.now();
        this.totalDebits = totalDebits;
        this.totalCredits = totalCredits;
        this.unbalancedTransfers = unbalancedTransfers;
        this.missingLedgerTransfers = missingLedgerTransfers;
        this.accountMismatches = accountMismatches;
        boolean clean = totalDebits.compareTo(totalCredits) == 0
                && unbalancedTransfers == 0
                && missingLedgerTransfers == 0
                && accountMismatches == 0;
        this.status = clean ? ReconciliationStatus.BALANCED : ReconciliationStatus.MISMATCH;
    }
}