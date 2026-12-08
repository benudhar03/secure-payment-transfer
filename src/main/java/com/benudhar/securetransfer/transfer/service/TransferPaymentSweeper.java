package com.benudhar.securetransfer.transfer.service;

import com.benudhar.securetransfer.transfer.dto.Transfer;
import com.benudhar.securetransfer.transfer.enums.TransferStatus;
import com.benudhar.securetransfer.transfer.repository.TransferRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

/**
 * Finishes payment-funded transfers that are still PAYMENT_PENDING: the payment was pending
 * when the request returned (completed later by a webhook), or the process died mid-flow.
 * Polling is the simple version; later the payment-captured event can trigger settlement
 * directly and this job becomes a safety net.
 */
@Component
@ConditionalOnProperty(prefix = "transfer.payment-sweeper", name = "enabled", havingValue = "true", matchIfMissing = true)
public class TransferPaymentSweeper {

    private static final Logger log = LoggerFactory.getLogger(TransferPaymentSweeper.class);

    private final TransferRepository transferRepository;
    private final TransferService transferService;
    private final Duration abandonAfter;

    public TransferPaymentSweeper(TransferRepository transferRepository,
                                  TransferService transferService,
                                  @Value("${transfer.payment-sweeper.abandon-after:PT10M}") Duration abandonAfter) {
        this.transferRepository = transferRepository;
        this.transferService = transferService;
        this.abandonAfter = abandonAfter;
    }

    @Scheduled(fixedDelayString = "${transfer.payment-sweeper.interval-ms:15000}")
    public void sweep() {
        Instant abandonCutoff = Instant.now().minus(abandonAfter);
        List<Transfer> waiting = transferRepository.findTop100ByStatusOrderByCreatedAtAsc(TransferStatus.PAYMENT_PENDING);

        for (Transfer transfer : waiting) {
            try {
                // A transfer with no payment may still be starting on a request thread, so give it time.
                boolean abandon = transfer.getPaymentId() == null && transfer.getCreatedAt().isBefore(abandonCutoff);
                if (transfer.getPaymentId() == null && !abandon) {
                    continue;
                }
                transferService.progressPaymentPendingTransfer(transfer.getId(), abandon);
            } catch (RuntimeException ex) {
                log.error("Could not progress transfer {}", transfer.getId(), ex);
            }
        }
    }
}