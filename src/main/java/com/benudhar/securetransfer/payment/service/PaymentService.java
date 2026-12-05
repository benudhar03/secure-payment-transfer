package com.benudhar.securetransfer.payment.service;

import com.benudhar.securetransfer.exception.IdempotencyConflictException;
import com.benudhar.securetransfer.exception.InvalidPaymentStateException;
import com.benudhar.securetransfer.exception.PaymentNotFoundException;
import com.benudhar.securetransfer.exception.RefundExceedsPaymentException;
import com.benudhar.securetransfer.exception.UnsupportedPaymentNetworkException;
import com.benudhar.securetransfer.payment.adapter.PaymentNetworkAdapter;
import com.benudhar.securetransfer.payment.dto.CreatePaymentRequest;
import com.benudhar.securetransfer.payment.dto.PaymentResponse;
import com.benudhar.securetransfer.payment.dto.RefundRequest;
import com.benudhar.securetransfer.payment.dto.RefundResponse;
import com.benudhar.securetransfer.payment.entity.Payment;
import com.benudhar.securetransfer.payment.enums.PaymentNetwork;
import com.benudhar.securetransfer.payment.enums.PaymentStatus;
import com.benudhar.securetransfer.payment.repo.PaymentRepository;
import com.benudhar.securetransfer.refund.Refund;
import com.benudhar.securetransfer.refund.RefundRepository;
import com.benudhar.securetransfer.utils.ApplicationUtil;
import com.benudhar.securetransfer.webhook.enums.WebhookEventRequest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import static com.benudhar.securetransfer.constants.ApplicationConstant.*;

@Service
public class PaymentService implements ProviderPaymentEventHandler {

    private final PaymentRepository paymentRepository;
    private final RefundRepository refundRepository;
    private final Map<PaymentNetwork, PaymentNetworkAdapter> adapters;

    public PaymentService(PaymentRepository paymentRepository,
                          RefundRepository refundRepository,
                          List<PaymentNetworkAdapter> adapterList) {
        this.paymentRepository = paymentRepository;
        this.refundRepository = refundRepository;
        this.adapters = indexByNetwork(adapterList);
    }

    public PaymentResponse initiatePayment(String idempotencyKey, CreatePaymentRequest request) {

        String key = ApplicationUtil.normalizeKey(idempotencyKey);
        return paymentRepository.findByIdempotencyKey(key)
                .map(existing -> replay(existing, request))
                .orElseGet(() -> createOrReplay(key, request));
    }

    private PaymentResponse createOrReplay(String key, CreatePaymentRequest request) {
        Payment payment = new Payment(
                key,
                request.merchantReference(),
                request.amount(),
                request.currency().toUpperCase(Locale.ROOT),
                request.network()
        );
        try {
            return PaymentResponse.from(paymentRepository.saveAndFlush(payment));
        } catch (DataIntegrityViolationException ex) {
            // A concurrent request with the same key won the race: return its result.
            Payment existing = paymentRepository.findByIdempotencyKey(key)
                    .orElseThrow(() -> ex);
            return replay(existing, request);
        }
    }

    private PaymentResponse replay(Payment existing, CreatePaymentRequest request) {
        ApplicationUtil.validateIdempotentRequest(existing, request);
        return PaymentResponse.from(existing);
    }

    @Transactional
    public PaymentResponse authorizePayment(UUID paymentId) {
        Payment payment = lockPayment(paymentId);

        if (payment.getStatus() != PaymentStatus.INITIATED) {
            throw new InvalidPaymentStateException("Only INITIATED payments can be authorized");
        }

        PaymentNetworkAdapter.NetworkResult result = adapter(payment).authorize(
                payment.getId().toString(),
                payment.getAmount(),
                payment.getCurrency());

        if (result.pending()) {
            payment.setStatus(PaymentStatus.PENDING);
        } else if (result.successful()) {
            payment.authorize(result.externalReference());
        } else {
            payment.fail();
        }

        return PaymentResponse.from(payment);
    }


    @Transactional
    public PaymentResponse capturePayment(UUID paymentId, BigDecimal amount) {
        Payment payment = lockPayment(paymentId);

        if (payment.getStatus() != PaymentStatus.AUTHORIZED) {
            throw new InvalidPaymentStateException("Only AUTHORIZED payments can be captured");
        }

        validatePositiveAmount(amount);

        if (amount.compareTo(payment.getAmount()) > 0) {
            throw new IllegalArgumentException("Capture amount cannot exceed authorized amount");
        }

        PaymentNetworkAdapter.NetworkResult result = adapter(payment).capture(
                payment.getExternalReference(),
                amount);

        if (result.pending()) {
            payment.setStatus(PaymentStatus.PENDING);
        } else if (result.successful()) {
            payment.capture(amount);
        } else {
            throw new InvalidPaymentStateException("Payment capture was declined by the provider");
        }

        return PaymentResponse.from(payment);
    }


    @Transactional
    public RefundResponse refundPayment(UUID paymentId, String idempotencyKey, RefundRequest request) {
        String key = ApplicationUtil.normalizeKey(idempotencyKey);

        // Row lock serializes concurrent refunds for the same payment.
        Payment payment = lockPayment(paymentId);

        // Replay check comes first: after a full refund the payment is REFUNDED,
        // and a retry must return the original refund, not a state error.
        Optional<Refund> existing = refundRepository.findByPaymentIdAndIdempotencyKey(paymentId, key);
        if (existing.isPresent()) {
            return replayRefund(existing.get(), request);
        }

        if (payment.getStatus() != PaymentStatus.CAPTURED
                && payment.getStatus() != PaymentStatus.PARTIALLY_REFUNDED) {
            throw new InvalidPaymentStateException("Only captured payments can be refunded");
        }

        BigDecimal refundAmount = request.amount();
        validatePositiveAmount(refundAmount);

        // Count SUCCESS and PENDING refunds so pending ones cannot be over-refunded.
        BigDecimal alreadyRefunded = refundRepository.findByPaymentId(paymentId)
                .stream()
                .filter(r -> REFUND_SUCCESS.equals(r.getStatus())
                        || REFUND_PENDING.equals(r.getStatus()))
                .map(Refund::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal remainingRefundable = payment.getCapturedAmount().subtract(alreadyRefunded);

        if (refundAmount.compareTo(remainingRefundable) > 0) {
            throw new RefundExceedsPaymentException(paymentId, refundAmount, remainingRefundable);
        }

        PaymentNetworkAdapter.NetworkResult result = adapter(payment).refund(
                payment.getExternalReference(),
                refundAmount);

        String refundStatus;
        if (result.successful()) {
            refundStatus = REFUND_SUCCESS;
        } else if (result.pending()) {
            refundStatus = REFUND_PENDING;
        } else {
            refundStatus = REFUND_FAILED;
        }

        Refund refund = refundRepository.save(
                new Refund(paymentId, refundAmount, refundStatus, result.externalReference(), key));

        if (result.successful()) {
            BigDecimal totalRefunded = alreadyRefunded.add(refundAmount);
            if (totalRefunded.compareTo(payment.getCapturedAmount()) == 0) {
                payment.setStatus(PaymentStatus.REFUNDED);
            } else {
                payment.setStatus(PaymentStatus.PARTIALLY_REFUNDED);
            }
        } else if (result.pending()) {
            payment.setStatus(PaymentStatus.REFUND_PENDING);
        }

        return RefundResponse.from(refund);
    }

    private RefundResponse replayRefund(Refund previous, RefundRequest request) {
        if (previous.getAmount().compareTo(request.amount()) != 0) {
            throw new IdempotencyConflictException(
                    "Idempotency key was already used with a different refund request");
        }
        return RefundResponse.from(previous);
    }

    @Transactional
    public PaymentResponse reversePayment(UUID paymentId) {
        Payment payment = lockPayment(paymentId);

        if (payment.getStatus() != PaymentStatus.AUTHORIZED) {
            throw new InvalidPaymentStateException("Only AUTHORIZED payments can be reversed");
        }

        PaymentNetworkAdapter.NetworkResult result =
                adapter(payment).reverse(payment.getExternalReference());

        if (result.successful()) {
            payment.reverse();
        } else if (result.pending()) {
            payment.setStatus(PaymentStatus.PENDING);
        } else {
            throw new InvalidPaymentStateException("Payment reversal was declined by the provider");
        }

        return PaymentResponse.from(payment);
    }


    @Transactional(readOnly = true)
    public PaymentResponse getPayment(UUID paymentId) {
        return PaymentResponse.from(findPayment(paymentId));
    }


    /**
     * Handles provider notifications.
     * Assumption: event.paymentReference contains our internal payment UUID.
     * Duplicate deliveries are treated as no-ops so providers stop retrying.
     */
    @Override
    @Transactional
    public void processProviderEvent(WebhookEventRequest event) {
        UUID paymentId;
        try {
            paymentId = UUID.fromString(event.paymentReference());
        } catch (IllegalArgumentException | NullPointerException ex) {
            throw new IllegalArgumentException("Invalid payment reference in provider event");
        }

        Payment payment = lockPayment(paymentId);

        if (event.currency() != null
                && !payment.getCurrency().equalsIgnoreCase(event.currency())) {
            throw new InvalidPaymentStateException("Webhook currency does not match payment currency");
        }

        switch (event.eventType()) {

            case PAYMENT_AUTHORIZED -> {
                checkWebhookAmount(payment, event);
                if (payment.getStatus() == PaymentStatus.AUTHORIZED) {
                    return; // duplicate delivery
                }
                requireStatus(payment, "AUTHORIZED",
                        PaymentStatus.INITIATED, PaymentStatus.PENDING);
                payment.authorize(event.externalTransactionId());
            }

            case PAYMENT_CAPTURED -> {
                // Partial captures are allowed, so the amount is not compared
                // with the full payment amount here.
                if (payment.getStatus() == PaymentStatus.CAPTURED) {
                    return; // duplicate delivery
                }
                requireStatus(payment, "CAPTURED",
                        PaymentStatus.AUTHORIZED, PaymentStatus.PENDING);

                BigDecimal capturedAmount = event.amount() != null ? event.amount() : payment.getAmount();
                if (capturedAmount.signum() <= 0 || capturedAmount.compareTo(payment.getAmount()) > 0) {
                    throw new IllegalArgumentException("Invalid captured amount in provider event");
                }
                payment.capture(capturedAmount);
            }

            case PAYMENT_FAILED -> {
                if (payment.getStatus() == PaymentStatus.FAILED) {
                    return; // duplicate delivery
                }
                requireStatus(payment, "FAILED",
                        PaymentStatus.INITIATED, PaymentStatus.PENDING);
                payment.fail();
            }

            case PAYMENT_REVERSED, PAYMENT_CANCELLED -> {
                if (payment.getStatus() == PaymentStatus.REVERSED) {
                    return; // duplicate delivery
                }
                requireStatus(payment, "REVERSED",
                        PaymentStatus.AUTHORIZED, PaymentStatus.PENDING);
                payment.reverse();
            }

            default -> throw new IllegalArgumentException(
                    "Unsupported payment webhook event: " + event.eventType());
        }
    }

    private void checkWebhookAmount(Payment payment, WebhookEventRequest event) {
        if (event.amount() != null && payment.getAmount().compareTo(event.amount()) != 0) {
            throw new InvalidPaymentStateException("Webhook amount does not match payment amount");
        }
    }

    private void requireStatus(Payment payment, String target, PaymentStatus... allowed) {
        for (PaymentStatus status : allowed) {
            if (payment.getStatus() == status) {
                return;
            }
        }
        throw new InvalidPaymentStateException("Payment cannot transition to " + target
                + " from " + payment.getStatus());
    }


    private static Map<PaymentNetwork, PaymentNetworkAdapter> indexByNetwork(
            List<PaymentNetworkAdapter> adapterList) {

        Map<PaymentNetwork, PaymentNetworkAdapter> map = adapterList.stream()
                .collect(Collectors.toMap(
                        PaymentNetworkAdapter::network,
                        Function.identity(),
                        (a, b) -> {
                            throw new IllegalStateException(
                                    "Multiple adapters configured for network %s: %s and %s"
                                            .formatted(a.network(),
                                                    a.getClass().getSimpleName(),
                                                    b.getClass().getSimpleName()));
                        },
                        () -> new EnumMap<>(PaymentNetwork.class)));
        return Collections.unmodifiableMap(map);
    }

    private PaymentNetworkAdapter adapter(Payment payment) {
        PaymentNetworkAdapter adapter = adapters.get(payment.getNetwork());
        if (adapter == null) {
            throw new UnsupportedPaymentNetworkException(payment.getNetwork());
        }
        return adapter;
    }

    private void validatePositiveAmount(BigDecimal amount) {
        if (amount == null || amount.signum() <= 0) {
            throw new IllegalArgumentException("Amount must be greater than zero");
        }
    }

    /** Plain read, no lock. Use for read-only access. */
    private Payment findPayment(UUID paymentId) {
        return paymentRepository.findById(paymentId)
                .orElseThrow(() -> new PaymentNotFoundException(paymentId));
    }

    /** Loads the payment with a row lock. Use for every state change. */
    private Payment lockPayment(UUID paymentId) {
        return paymentRepository.findByIdForUpdate(paymentId)
                .orElseThrow(() -> new PaymentNotFoundException(paymentId));
    }
}