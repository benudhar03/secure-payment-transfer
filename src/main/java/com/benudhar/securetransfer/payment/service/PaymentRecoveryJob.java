package com.benudhar.securetransfer.payment.service;

import com.benudhar.securetransfer.payment.entity.Payment;
import com.benudhar.securetransfer.payment.enums.PaymentStatus;
import com.benudhar.securetransfer.payment.repo.PaymentRepository;
import com.benudhar.securetransfer.refund.Refund;
import com.benudhar.securetransfer.refund.RefundRepository;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import static com.benudhar.securetransfer.constants.ApplicationConstant.REFUND_PENDING;

/**
 * Resolves operations whose outcome was never recorded (crash or provider timeout between
 * "intent saved" and "result saved"). The threshold must be well above the provider timeout,
 * otherwise the job could re-drive a call that is still legitimately running.
 */
@Component
@ConditionalOnProperty(prefix = "payment.recovery", name = "enabled", havingValue = "true", matchIfMissing = true)
public class PaymentRecoveryJob {

    private static final Logger log = LoggerFactory.getLogger(PaymentRecoveryJob.class);

    private static final Set<PaymentStatus> IN_FLIGHT =
            EnumSet.of(PaymentStatus.AUTHORIZING, PaymentStatus.CAPTURING, PaymentStatus.REVERSING);

    private final PaymentRepository paymentRepository;
    private final RefundRepository refundRepository;
    private final PaymentService paymentService;
    private final MeterRegistry metrics;
    private final Duration stuckAfter;

    public PaymentRecoveryJob(PaymentRepository paymentRepository,
                              RefundRepository refundRepository,
                              PaymentService paymentService,
                              MeterRegistry metrics,
                              @Value("${payment.recovery.stuck-after:PT5M}") Duration stuckAfter) {
        this.paymentRepository = paymentRepository;
        this.refundRepository = refundRepository;
        this.paymentService = paymentService;
        this.metrics = metrics;
        this.stuckAfter = stuckAfter;
    }

    @Scheduled(fixedDelayString = "${payment.recovery.interval-ms:60000}")
    public void recover() {
        Instant cutoff = Instant.now().minus(stuckAfter);

        List<Payment> stuckPayments = paymentRepository.findByStatusInAndUpdatedAtBefore(IN_FLIGHT, cutoff);
        for (Payment payment : stuckPayments) {
            try {
                recoverPayment(payment);
            } catch (RuntimeException ex) {
                metrics.counter("payments.recovery", "result", "error").increment();
                log.error("Recovery failed for payment {} in status {}", payment.getId(), payment.getStatus(), ex);
            }
        }

        List<Refund> stuckRefunds = refundRepository
                .findByStatusAndExternalReferenceIsNullAndCreatedAtBefore(REFUND_PENDING, cutoff);
        for (Refund refund : stuckRefunds) {
            metrics.counter("payments.recovery", "result", "needs_review").increment();
            log.error("Refund {} for payment {} has no provider reference since {}; needs manual review",
                    refund.getId(), refund.getPaymentId(), refund.getCreatedAt());
        }
    }

    private void recoverPayment(Payment payment) {
        switch (payment.getStatus()) {
            case AUTHORIZING -> {
                paymentService.resumeAuthorization(payment.getId());
                metrics.counter("payments.recovery", "result", "redriven").increment();
            }
            case REVERSING -> {
                paymentService.resumeReversal(payment.getId());
                metrics.counter("payments.recovery", "result", "redriven").increment();
            }
            default -> {
                // CAPTURING: the intended capture amount is not stored, so re-driving could
                // capture the wrong amount. A person must resolve it.
                metrics.counter("payments.recovery", "result", "needs_review").increment();
                log.error("Payment {} stuck in {} since {}; needs manual review",
                        payment.getId(), payment.getStatus(), payment.getUpdatedAt());
            }
        }
    }
}