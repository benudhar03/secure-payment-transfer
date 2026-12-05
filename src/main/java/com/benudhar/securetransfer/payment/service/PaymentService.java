package com.benudhar.securetransfer.payment.service;

import com.benudhar.securetransfer.exception.UnsupportedPaymentNetworkException;
import com.benudhar.securetransfer.payment.enums.PaymentNetwork;
import com.benudhar.securetransfer.payment.repo.PaymentRepository;
import com.benudhar.securetransfer.payment.enums.PaymentStatus;
import com.benudhar.securetransfer.payment.adapter.PaymentNetworkAdapter;
import com.benudhar.securetransfer.payment.dto.CreatePaymentRequest;
import com.benudhar.securetransfer.payment.dto.PaymentResponse;
import com.benudhar.securetransfer.payment.dto.RefundRequest;
import com.benudhar.securetransfer.payment.dto.RefundResponse;
import com.benudhar.securetransfer.payment.entity.Payment;
import com.benudhar.securetransfer.refund.Refund;
import com.benudhar.securetransfer.refund.RefundRepository;

import com.benudhar.securetransfer.webhook.enums.WebhookEventRequest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class PaymentService implements ProviderPaymentEventHandler {

    private static final int MAX_KEY_LENGTH = 128;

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

    public PaymentResponse initiate(String idempotencyKey, CreatePaymentRequest request) {
        String key = normalizeKey(idempotencyKey);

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
        validateIdempotentRequest(existing, request); // throws a 409/422 if the payload differs
        return PaymentResponse.from(existing);
    }

    private String normalizeKey(String key) {
        if (key == null || key.isBlank()) {
            throw new IllegalArgumentException("Idempotency-Key header is required");
        }
        String trimmed = key.trim();
        if (trimmed.length() > MAX_KEY_LENGTH) {
            throw new IllegalArgumentException("Idempotency-Key must be at most " + MAX_KEY_LENGTH + " characters");
        }
        return trimmed;
    }

    /**
     * Authorizes an initiated payment.
     */
    @Transactional
    public PaymentResponse authorize(UUID paymentId) {

        Payment payment = getPayment(paymentId);
        if (payment.getStatus() != PaymentStatus.INITIATED) {
            throw new IllegalStateException(
                    "Only INITIATED payments can be authorized");
        }
        PaymentNetworkAdapter.NetworkResult result =
                adapter(payment).authorize(
                        payment.getId().toString(),
                        payment.getAmount(),
                        payment.getCurrency()
                );

        if (result.pending()) {
            payment.setStatus(PaymentStatus.PENDING);

        } else if (result.successful()) {
            payment.authorize(result.externalReference());

        } else {
            payment.fail();
        }

        return PaymentResponse.from(payment);
    }

    /**
     * Captures an authorized payment.
     */
    @Transactional
    public PaymentResponse capture(UUID paymentId, BigDecimal amount) {

        Payment payment = getPayment(paymentId);

        if (payment.getStatus() != PaymentStatus.AUTHORIZED) {
            throw new IllegalStateException(
                    "Only AUTHORIZED payments can be captured");
        }

        validatePositiveAmount(amount);

        if (amount.compareTo(payment.getAmount()) > 0) {
            throw new IllegalArgumentException(
                    "Capture amount cannot exceed authorized amount");
        }

        PaymentNetworkAdapter.NetworkResult result =
                adapter(payment).capture(
                        payment.getExternalReference(),
                        amount
                );

        if (result.pending()) {
            payment.setStatus(PaymentStatus.PENDING);

        } else if (result.successful()) {
            payment.capture(amount);

        } else {
            throw new IllegalStateException(
                    "Payment capture was declined by the provider");
        }

        return PaymentResponse.from(payment);
    }

    /**
     * Initiates a full or partial refund.
     */
    @Transactional
    public RefundResponse refund(UUID paymentId, RefundRequest request) {

        Payment payment = getPayment(paymentId);
        if (payment.getStatus() != PaymentStatus.CAPTURED
                && payment.getStatus() != PaymentStatus.PARTIALLY_REFUNDED) {

            throw new IllegalStateException(
                    "Only captured payments can be refunded");
        }

        BigDecimal refundAmount = request.amount();
        validatePositiveAmount(refundAmount);

        BigDecimal alreadyRefunded = refundRepository
                .findByPaymentId(paymentId)
                .stream()
                .filter(refund -> "SUCCESS".equals(refund.getStatus()))
                .map(Refund::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal remainingRefundableAmount =
                payment.getCapturedAmount().subtract(alreadyRefunded);

        if (refundAmount.compareTo(remainingRefundableAmount) > 0) {
            throw new IllegalArgumentException(
                    "Refund amount exceeds remaining refundable amount");
        }

        PaymentNetworkAdapter.NetworkResult result =
                adapter(payment).refund(
                        payment.getExternalReference(),
                        refundAmount
                );

        String refundStatus;

        if (result.successful()) {
            refundStatus = "SUCCESS";

        } else if (result.pending()) {
            refundStatus = "PENDING";

        } else {
            refundStatus = "FAILED";
        }

        Refund refund = refundRepository.save(
                new Refund(
                        paymentId,
                        refundAmount,
                        refundStatus,
                        result.externalReference()
                )
        );

        if (result.successful()) {

            BigDecimal totalRefunded =
                    alreadyRefunded.add(refundAmount);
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

    /**
     * Reverses an authorized payment.
     */
    @Transactional
    public PaymentResponse reverse(UUID paymentId) {

        Payment payment = getPayment(paymentId);

        if (payment.getStatus() != PaymentStatus.AUTHORIZED) {
            throw new IllegalStateException(
                    "Only AUTHORIZED payments can be reversed");
        }

        PaymentNetworkAdapter.NetworkResult result =
                adapter(payment).reverse(payment.getExternalReference());

        if (result.successful()) {
            payment.reverse();

        } else if (result.pending()) {
            payment.setStatus(PaymentStatus.PENDING);

        } else {
            throw new IllegalStateException(
                    "Payment reversal was declined by the provider");
        }

        return PaymentResponse.from(payment);
    }

    /**
     * Retrieves payment details.
     */
    @Transactional(readOnly = true)
    public PaymentResponse get(UUID paymentId) {

        return PaymentResponse.from(getPayment(paymentId));
    }

    /**
     * Handles payment notifications received through webhooks.
     *
     * Assumption: event.paymentReference contains our internal payment UUID.
     */
    @Override
    @Transactional
    public void processProviderEvent(WebhookEventRequest event) {

        UUID paymentId;

        try {
            paymentId = UUID.fromString(event.paymentReference());
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException(
                    "Invalid payment reference in provider event");
        }

        Payment payment = getPayment(paymentId);

        if (event.amount() != null
                && payment.getAmount().compareTo(event.amount()) != 0) {
            throw new IllegalStateException(
                    "Webhook amount does not match payment amount");
        }

        if (event.currency() != null
                && !payment.getCurrency().equalsIgnoreCase(event.currency())) {
            throw new IllegalStateException(
                    "Webhook currency does not match payment currency");
        }

        switch (event.eventType()) {

            case PAYMENT_AUTHORIZED -> {
                if (payment.getStatus() != PaymentStatus.INITIATED
                        && payment.getStatus() != PaymentStatus.PENDING) {
                    throw new IllegalStateException(
                            "Payment cannot transition to AUTHORIZED");
                }

                payment.authorize(event.externalTransactionId());
            }

            case PAYMENT_CAPTURED -> {
                if (payment.getStatus() != PaymentStatus.AUTHORIZED) {
                    throw new IllegalStateException(
                            "Only authorized payments can be captured");
                }

                payment.capture(event.amount());
            }

            case PAYMENT_FAILED -> {
                if (payment.getStatus() != PaymentStatus.INITIATED
                        && payment.getStatus() != PaymentStatus.PENDING) {
                    throw new IllegalStateException(
                            "Payment cannot transition to FAILED");
                }

                payment.fail();
            }

            case PAYMENT_REVERSED, PAYMENT_CANCELLED -> {
                if (payment.getStatus() != PaymentStatus.AUTHORIZED) {
                    throw new IllegalStateException(
                            "Only authorized payments can be reversed");
                }

                payment.reverse();
            }

            default -> throw new IllegalArgumentException(
                    "Unsupported payment webhook event: " + event.eventType()
            );
        }
    }

    private void validateIdempotentRequest(
            Payment existing,
            CreatePaymentRequest request) {

        boolean sameRequest =
                existing.getMerchantReference().equals(request.merchantReference())
                        && existing.getAmount().compareTo(request.amount()) == 0
                        && existing.getCurrency().equalsIgnoreCase(request.currency())
                        && existing.getNetwork() == request.network();

        if (!sameRequest) {
            throw new IllegalStateException(
                    "Idempotency key was already used with a different payment request");
        }
    }

    private void validatePositiveAmount(BigDecimal amount) {

        if (amount == null || amount.signum() <= 0) {
            throw new IllegalArgumentException(
                    "Amount must be greater than zero");
        }
    }

    private Payment getPayment(UUID paymentId) {

        return paymentRepository.findById(paymentId)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Payment not found: " + paymentId));
    }

    private PaymentNetworkAdapter adapter(Payment payment) {

        PaymentNetworkAdapter adapter =
                adapters.get(payment.getNetwork());

        if (adapter == null) {
            throw new IllegalStateException(
                    "No adapter configured for " + payment.getNetwork());
        }

        return adapter;
    }

}
