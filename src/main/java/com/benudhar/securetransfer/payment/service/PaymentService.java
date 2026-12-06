package com.benudhar.securetransfer.payment.service;

import com.benudhar.securetransfer.exception.IdempotencyConflictException;
import com.benudhar.securetransfer.exception.InvalidPaymentStateException;
import com.benudhar.securetransfer.exception.PaymentDeclinedException;
import com.benudhar.securetransfer.exception.PaymentNotFoundException;
import com.benudhar.securetransfer.exception.RefundExceedsPaymentException;
import com.benudhar.securetransfer.exception.UnsupportedPaymentNetworkException;
import com.benudhar.securetransfer.payment.adapter.PaymentNetworkAdapter;
import com.benudhar.securetransfer.payment.adapter.PaymentNetworkAdapter.NetworkResult;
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
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;

import static com.benudhar.securetransfer.constants.ApplicationConstant.*;
import static com.benudhar.securetransfer.payment.enums.PaymentStatus.*;
import static com.benudhar.securetransfer.payment.enums.PaymentStatus.REFUND_PENDING;

/**
 * Payment operations follow a three-step pattern so that no database transaction or row lock
 * is ever held while a provider is being called:
 *
 *   1. short transaction: lock the payment, validate, move it to an in-flight status, commit
 *   2. provider call, outside any transaction
 *   3. short transaction: lock the payment again and record the provider's answer
 *
 * If the process dies or the provider times out between 1 and 3, the payment stays in its
 * in-flight status and PaymentRecoveryJob resolves it. These operations must therefore NOT be
 * called from inside another transaction.
 */
@Service
public class PaymentService implements ProviderPaymentEventHandler {

    private static final Logger log = LoggerFactory.getLogger(PaymentService.class);

    /** Webhook events that arrive late or twice for a payment already at or past that point are ignored. */
    private static final Set<PaymentStatus> AT_OR_PAST_AUTHORIZED = EnumSet.of(
            AUTHORIZED, CAPTURING, CAPTURED, REVERSING, REVERSED, REFUND_PENDING, PARTIALLY_REFUNDED, REFUNDED);
    private static final Set<PaymentStatus> AT_OR_PAST_CAPTURED = EnumSet.of(
            CAPTURED, REFUND_PENDING, PARTIALLY_REFUNDED, REFUNDED);

    private final PaymentRepository paymentRepository;
    private final RefundRepository refundRepository;
    private final Map<PaymentNetwork, PaymentNetworkAdapter> adapters;
    private final TransactionTemplate tx;
    private final MeterRegistry metrics;

    public PaymentService(PaymentRepository paymentRepository,
                          RefundRepository refundRepository,
                          List<PaymentNetworkAdapter> adapterList,
                          PlatformTransactionManager transactionManager,
                          MeterRegistry metrics) {
        this.paymentRepository = paymentRepository;
        this.refundRepository = refundRepository;
        this.adapters = indexByNetwork(adapterList);
        this.tx = new TransactionTemplate(transactionManager);
        this.metrics = metrics;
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
                request.network());
        try {
            return PaymentResponse.from(paymentRepository.saveAndFlush(payment));
        } catch (DataIntegrityViolationException ex) {
            // A concurrent request with the same key won the race: return its result.
            Payment existing = paymentRepository.findByIdempotencyKey(key).orElseThrow(() -> ex);
            return replay(existing, request);
        }
    }

    private PaymentResponse replay(Payment existing, CreatePaymentRequest request) {
        ApplicationUtil.validateIdempotentRequest(existing, request);
        return PaymentResponse.from(existing);
    }

    public PaymentResponse authorizePayment(UUID paymentId) {
        PaymentIntent intent = tx.execute(status -> {
            Payment payment = lockPayment(paymentId);
            PaymentStateMachine.require(payment.getStatus(), AUTHORIZING);
            PaymentNetworkAdapter adapter = adapterFor(payment.getNetwork());
            payment.setStatus(AUTHORIZING);
            return PaymentIntent.of(payment, adapter, payment.getAmount());
        });
        return finishAuthorization(intent);
    }

    /** Used by the recovery job to re-drive an authorization whose outcome was never recorded. */
    public PaymentResponse resumeAuthorization(UUID paymentId) {
        PaymentIntent intent = tx.execute(status -> {
            Payment payment = lockPayment(paymentId);
            if (payment.getStatus() != AUTHORIZING) {
                return null; // resolved meanwhile
            }
            return PaymentIntent.of(payment, adapterFor(payment.getNetwork()), payment.getAmount());
        });
        return intent == null ? getPayment(paymentId) : finishAuthorization(intent);
    }

    private PaymentResponse finishAuthorization(PaymentIntent intent) {
        Optional<NetworkResult> outcome = callProvider("authorize", intent.network(), intent.paymentId(),
                () -> intent.adapter().authorize(
                        intent.paymentId().toString(), intent.amount(), intent.currency()));

        if (outcome.isEmpty()) {
            return getPayment(intent.paymentId()); // outcome unknown: stays AUTHORIZING for recovery
        }
        NetworkResult result = outcome.get();

        return tx.execute(status -> {
            Payment payment = lockPayment(intent.paymentId());
            if (payment.getStatus() != AUTHORIZING) {
                return PaymentResponse.from(payment); // a webhook or recovery resolved it first
            }
            if (result.pending()) {
                payment.setStatus(PENDING);
            } else if (result.successful()) {
                applyTransition(payment, INITIATED, () -> payment.authorize(result.externalReference()));
            } else {
                applyTransition(payment, INITIATED, payment::fail);
            }
            count("authorize", result);
            return PaymentResponse.from(payment);
        });
    }

    public PaymentResponse capturePayment(UUID paymentId, BigDecimal amount) {
        validatePositiveAmount(amount);

        PaymentIntent intent = tx.execute(status -> {
            Payment payment = lockPayment(paymentId);
            PaymentStateMachine.require(payment.getStatus(), CAPTURING);
            if (amount.compareTo(payment.getAmount()) > 0) {
                throw new IllegalArgumentException("Capture amount cannot exceed authorized amount");
            }
            PaymentNetworkAdapter adapter = adapterFor(payment.getNetwork());
            payment.setStatus(CAPTURING);
            return PaymentIntent.of(payment, adapter, amount);
        });

        Optional<NetworkResult> outcome = callProvider("capture", intent.network(), paymentId,
                () -> intent.adapter().capture(intent.externalReference(), intent.amount()));

        if (outcome.isEmpty()) {
            return getPayment(paymentId); // outcome unknown: stays CAPTURING, flagged for review
        }
        NetworkResult result = outcome.get();

        StepOutcome step = tx.execute(status -> {
            Payment payment = lockPayment(paymentId);
            if (payment.getStatus() != CAPTURING) {
                return new StepOutcome(PaymentResponse.from(payment), false);
            }
            boolean declined = false;
            if (result.pending()) {
                payment.setStatus(PENDING);
            } else if (result.successful()) {
                applyTransition(payment, AUTHORIZED, () -> payment.capture(intent.amount()));
            } else {
                payment.setStatus(AUTHORIZED); // the authorization is still valid
                declined = true;
            }
            count("capture", result);
            return new StepOutcome(PaymentResponse.from(payment), declined);
        });

        if (step.declined()) {
            throw new PaymentDeclinedException("Payment capture was declined by the provider");
        }
        return step.response();
    }


    public PaymentResponse reversePayment(UUID paymentId) {
        PaymentIntent intent = tx.execute(status -> {
            Payment payment = lockPayment(paymentId);
            PaymentStateMachine.require(payment.getStatus(), REVERSING);
            PaymentNetworkAdapter adapter = adapterFor(payment.getNetwork());
            payment.setStatus(REVERSING);
            return PaymentIntent.of(payment, adapter, payment.getAmount());
        });
        return finishReversal(intent);
    }

    /** Used by the recovery job to re-drive a reversal whose outcome was never recorded. */
    public PaymentResponse resumeReversal(UUID paymentId) {
        PaymentIntent intent = tx.execute(status -> {
            Payment payment = lockPayment(paymentId);
            if (payment.getStatus() != REVERSING) {
                return null;
            }
            return PaymentIntent.of(payment, adapterFor(payment.getNetwork()), payment.getAmount());
        });
        return intent == null ? getPayment(paymentId) : finishReversal(intent);
    }

    private PaymentResponse finishReversal(PaymentIntent intent) {
        Optional<NetworkResult> outcome = callProvider("reverse", intent.network(), intent.paymentId(),
                () -> intent.adapter().reverse(intent.externalReference()));

        if (outcome.isEmpty()) {
            return getPayment(intent.paymentId());
        }
        NetworkResult result = outcome.get();

        StepOutcome step = tx.execute(status -> {
            Payment payment = lockPayment(intent.paymentId());
            if (payment.getStatus() != REVERSING) {
                return new StepOutcome(PaymentResponse.from(payment), false);
            }
            boolean declined = false;
            if (result.pending()) {
                payment.setStatus(PENDING);
            } else if (result.successful()) {
                applyTransition(payment, AUTHORIZED, payment::reverse);
            } else {
                payment.setStatus(AUTHORIZED);
                declined = true;
            }
            count("reverse", result);
            return new StepOutcome(PaymentResponse.from(payment), declined);
        });

        if (step.declined()) {
            throw new PaymentDeclinedException("Payment reversal was declined by the provider");
        }
        return step.response();
    }

    public RefundResponse refundPayment(UUID paymentId, String idempotencyKey, RefundRequest request) {
        String key = ApplicationUtil.normalizeKey(idempotencyKey);
        validatePositiveAmount(request.amount());

        RefundStart start = tx.execute(status -> beginRefund(paymentId, key, request));
        if (start.replay() != null) {
            return RefundResponse.from(start.replay());
        }
        RefundIntent intent = start.intent();

        Optional<NetworkResult> outcome = callProvider("refund", intent.network(), paymentId,
                () -> intent.adapter().refund(intent.externalReference(), intent.amount()));

        if (outcome.isEmpty()) {
            // Outcome unknown: the refund stays PENDING and keeps counting against the remaining amount.
            return tx.execute(status -> RefundResponse.from(loadRefund(intent.refundId())));
        }
        NetworkResult result = outcome.get();

        return tx.execute(status -> {
            Payment payment = lockPayment(paymentId);
            Refund refund = loadRefund(intent.refundId());
            if (!REFUND_PENDING.equals(refund.getStatus())) {
                return RefundResponse.from(refund);
            }

            if (result.successful()) {
                refund.complete(REFUND_SUCCESS, result.externalReference());
                BigDecimal totalRefunded = refundRepository.findByPaymentId(paymentId).stream()
                        .filter(r -> REFUND_SUCCESS.equals(r.getStatus()))
                        .map(Refund::getAmount)
                        .reduce(BigDecimal.ZERO, BigDecimal::add);
                payment.setStatus(totalRefunded.compareTo(payment.getCapturedAmount()) == 0
                        ? REFUNDED : PARTIALLY_REFUNDED);
            } else if (result.pending()) {
                refund.complete(REFUND_PENDING.name(), result.externalReference());
                payment.setStatus(REFUND_PENDING);
            } else {
                refund.complete(REFUND_FAILED, null);
            }
            count("refund", result);
            return RefundResponse.from(refund);
        });
    }

    /** Validates the refund and records it as PENDING so it counts against the refundable amount. */
    private RefundStart beginRefund(UUID paymentId, String key, RefundRequest request) {
        Payment payment = lockPayment(paymentId);

        // Replay check first: after a full refund the payment is REFUNDED, and a retry
        // must return the original refund, not a state error.
        Optional<Refund> existing = refundRepository.findByPaymentIdAndIdempotencyKey(paymentId, key);
        if (existing.isPresent()) {
            return new RefundStart(checkSameRefundRequest(existing.get(), request), null);
        }

        if (payment.getStatus() != CAPTURED && payment.getStatus() != PARTIALLY_REFUNDED) {
            throw new InvalidPaymentStateException("Only captured payments can be refunded");
        }

        BigDecimal alreadyRefunded = refundRepository.findByPaymentId(paymentId).stream()
                .filter(r -> REFUND_SUCCESS.equals(r.getStatus()) || REFUND_PENDING.equals(r.getStatus()))
                .map(Refund::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal remaining = payment.getCapturedAmount().subtract(alreadyRefunded);
        if (request.amount().compareTo(remaining) > 0) {
            throw new RefundExceedsPaymentException(paymentId, request.amount(), remaining);
        }

        PaymentNetworkAdapter adapter = adapterFor(payment.getNetwork());
        Refund refund = refundRepository.save(
                new Refund(paymentId, request.amount(), REFUND_PENDING.name(), null, key));

        return new RefundStart(null, new RefundIntent(
                refund.getId(), payment.getNetwork(), adapter,
                payment.getExternalReference(), request.amount()));
    }

    private Refund checkSameRefundRequest(Refund previous, RefundRequest request) {
        if (previous.getAmount().compareTo(request.amount()) != 0) {
            throw new IdempotencyConflictException(
                    "Idempotency key was already used with a different refund request");
        }
        return previous;
    }

    private Refund loadRefund(UUID refundId) {
        return refundRepository.findById(refundId)
                .orElseThrow(() -> new IllegalStateException("Refund disappeared: " + refundId));
    }


    @Transactional(readOnly = true)
    public PaymentResponse getPayment(UUID paymentId) {
        return PaymentResponse.from(findPayment(paymentId));
    }


    /**
     * Applies a provider notification. Duplicate or late deliveries for a payment already at or
     * past the target state are ignored so the provider stops retrying.
     * Assumption: event.paymentReference contains our internal payment UUID.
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

        if (event.currency() != null && !payment.getCurrency().equalsIgnoreCase(event.currency())) {
            throw new InvalidPaymentStateException("Webhook currency does not match payment currency");
        }

        switch (event.eventType()) {

            case PAYMENT_AUTHORIZED -> {
                checkWebhookAmount(payment, event);
                if (AT_OR_PAST_AUTHORIZED.contains(payment.getStatus())) {
                    log.info("Ignoring AUTHORIZED event for payment {} in status {}", paymentId, payment.getStatus());
                    return;
                }
                PaymentStateMachine.require(payment.getStatus(), AUTHORIZED);
                applyTransition(payment, INITIATED, () -> payment.authorize(event.externalTransactionId()));
            }

            case PAYMENT_CAPTURED -> {
                // Partial captures are allowed, so the amount is not compared with the full payment amount.
                if (AT_OR_PAST_CAPTURED.contains(payment.getStatus())) {
                    log.info("Ignoring CAPTURED event for payment {} in status {}", paymentId, payment.getStatus());
                    return;
                }
                PaymentStateMachine.require(payment.getStatus(), CAPTURED);

                BigDecimal capturedAmount = event.amount() != null ? event.amount() : payment.getAmount();
                if (capturedAmount.signum() <= 0 || capturedAmount.compareTo(payment.getAmount()) > 0) {
                    throw new IllegalArgumentException("Invalid captured amount in provider event");
                }
                applyTransition(payment, AUTHORIZED, () -> payment.capture(capturedAmount));
            }

            case PAYMENT_FAILED -> {
                if (payment.getStatus() == FAILED) {
                    return;
                }
                PaymentStateMachine.require(payment.getStatus(), FAILED);
                applyTransition(payment, INITIATED, payment::fail);
            }

            case PAYMENT_REVERSED, PAYMENT_CANCELLED -> {
                if (payment.getStatus() == REVERSED) {
                    return;
                }
                PaymentStateMachine.require(payment.getStatus(), REVERSED);
                applyTransition(payment, AUTHORIZED, payment::reverse);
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


    /**
     * Calls the provider outside any transaction. A thrown exception means the outcome is UNKNOWN
     * (the provider may have acted), so it is reported as empty and the payment is left in its
     * in-flight status for recovery instead of being marked failed. Adapters must set their own
     * connect and read timeouts.
     */
    private Optional<NetworkResult> callProvider(String operation, PaymentNetwork network,
                                                 UUID paymentId, Supplier<NetworkResult> call) {
        Timer.Sample sample = Timer.start(metrics);
        try {
            NetworkResult result = call.get();
            sample.stop(providerTimer(operation, network, result.status().name().toLowerCase(Locale.ROOT)));
            return Optional.of(result);
        } catch (RuntimeException ex) {
            sample.stop(providerTimer(operation, network, "error"));
            log.error("Provider call failed, outcome unknown: operation={} network={} paymentId={}",
                    operation, network, paymentId, ex);
            return Optional.empty();
        }
    }

    private Timer providerTimer(String operation, PaymentNetwork network, String outcome) {
        return metrics.timer("payments.provider.latency",
                "operation", operation, "network", network.name(), "outcome", outcome);
    }

    private void count(String operation, NetworkResult result) {
        metrics.counter("payments.operations",
                "operation", operation,
                "outcome", result.status().name().toLowerCase(Locale.ROOT)).increment();
    }

    /** The entity's transition methods assert the pre-operation state, so restore it before calling them. */
    private static void applyTransition(Payment payment, PaymentStatus preState, Runnable transition) {
        payment.setStatus(preState);
        transition.run();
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

    private PaymentNetworkAdapter adapterFor(PaymentNetwork network) {
        PaymentNetworkAdapter adapter = adapters.get(network);
        if (adapter == null) {
            throw new UnsupportedPaymentNetworkException(network);
        }
        return adapter;
    }

    private void validatePositiveAmount(BigDecimal amount) {
        if (amount == null || amount.signum() <= 0) {
            throw new IllegalArgumentException("Amount must be greater than zero");
        }
    }

    /** Plain read, no lock. */
    private Payment findPayment(UUID paymentId) {
        return paymentRepository.findById(paymentId)
                .orElseThrow(() -> new PaymentNotFoundException(paymentId));
    }

    /** Loads the payment with a row lock. Only call inside a short transaction. */
    private Payment lockPayment(UUID paymentId) {
        return paymentRepository.findByIdForUpdate(paymentId)
                .orElseThrow(() -> new PaymentNotFoundException(paymentId));
    }

    // ------------------------------------------------------------------
    // Internal carriers between the three steps
    // ------------------------------------------------------------------

    private record PaymentIntent(UUID paymentId, PaymentNetwork network, PaymentNetworkAdapter adapter,
                                 BigDecimal amount, String currency, String externalReference) {
        static PaymentIntent of(Payment payment, PaymentNetworkAdapter adapter, BigDecimal amount) {
            return new PaymentIntent(payment.getId(), payment.getNetwork(), adapter,
                    amount, payment.getCurrency(), payment.getExternalReference());
        }
    }

    private record RefundIntent(UUID refundId, PaymentNetwork network, PaymentNetworkAdapter adapter,
                                String externalReference, BigDecimal amount) {}

    private record RefundStart(Refund replay, RefundIntent intent) {}

    private record StepOutcome(PaymentResponse response, boolean declined) {}
}