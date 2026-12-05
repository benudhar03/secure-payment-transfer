package com.benudhar.securetransfer.reconciliation.scheduler;

import com.benudhar.securetransfer.reconciliation.service.ReconciliationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class ReconciliationScheduler {

    private static final Logger log =
            LoggerFactory.getLogger(ReconciliationScheduler.class);

    private final ReconciliationService reconciliationService;

    public ReconciliationScheduler(
            ReconciliationService reconciliationService) {
        this.reconciliationService = reconciliationService;
    }

    // Executes reconciliation every day at 1 AM.
    @Scheduled(cron = "0 0 1 * * *", zone = "Asia/Kolkata")
    public void executeDailyReconciliation() {
        log.info("Starting daily reconciliation");
        try {
            reconciliationService.runSummary();
            log.info("Daily reconciliation completed");
        } catch (Exception ex) {
            log.error("Daily reconciliation failed", ex);
        }
    }

}