
package com.benudhar.securetransfer.reconciliation.service;

import com.benudhar.securetransfer.exception.NoReconciliationRunException;
import com.benudhar.securetransfer.ledger.EntryType;
import com.benudhar.securetransfer.ledger.LedgerEntryRepository;
import com.benudhar.securetransfer.reconciliation.entity.ReconciliationRun;
import com.benudhar.securetransfer.reconciliation.repository.ReconciliationRunRepository;
import com.benudhar.securetransfer.reconciliation.response.ReconciliationResponse;
import com.benudhar.securetransfer.reconciliation.response.ReconciliationStatus;
import com.benudhar.securetransfer.transfer.TransferRepository;

import lombok.extern.slf4j.Slf4j;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
@Slf4j
public class ReconciliationService {

    private final LedgerEntryRepository ledgerRepository;
    private final TransferRepository transferRepository;
    private final ReconciliationRunRepository runRepository;

    public ReconciliationService(
            LedgerEntryRepository ledgerRepository, TransferRepository transferRepository,
            ReconciliationRunRepository runRepository) {

        this.ledgerRepository = ledgerRepository;
        this.transferRepository = transferRepository;
        this.runRepository = runRepository;
    }

    // Uses a consistent database snapshot during reconciliation.
    @Transactional(isolation = Isolation.REPEATABLE_READ)
    public ReconciliationResponse runSummary() {

        ReconciliationRun run = runRepository.save(
                new ReconciliationRun(
                        ledgerRepository.sumByType(EntryType.DEBIT),
                        ledgerRepository.sumByType(EntryType.CREDIT),
                        ledgerRepository.countUnbalancedTransfers(),
                        transferRepository.countCompletedTransfersWithoutLedgerEntries(),
                        ledgerRepository.countAccountMismatches()
                )
        );

        if (run.getStatus() == ReconciliationStatus.MISMATCH) {

            log.error(
                    "Reconciliation {} found mismatches: unbalancedTransfers={}, " +
                            "missingLedger={}, accountMismatches={}",
                    run.getId(),
                    run.getUnbalancedTransfers(),
                    run.getMissingLedgerTransfers(),
                    run.getAccountMismatches()
            );
        } else {
            log.info("Reconciliation {} balanced", run.getId());
        }
        return ReconciliationResponse.from(run);
    }

    @Transactional(readOnly = true)
    public ReconciliationResponse latest() {
        return runRepository.findFirstByOrderByRanAtDesc()
                .map(ReconciliationResponse::from)
                .orElseThrow(NoReconciliationRunException::new);
    }
}
