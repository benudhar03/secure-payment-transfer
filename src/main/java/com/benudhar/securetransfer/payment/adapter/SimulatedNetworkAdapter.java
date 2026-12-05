package com.benudhar.securetransfer.payment.adapter;

import java.math.BigDecimal;
import java.util.UUID;
import com.benudhar.securetransfer.payment.enums.PaymentNetwork;
import java.math.RoundingMode;
import java.util.Optional;

/**
 * Template for dummy gateways. Outcome is chosen by the cents of the amount:
 *   x.01 -> DECLINED
 *   x.02 -> PENDING (confirm later through the webhook)
 *   else -> SUCCESS
 * Subclasses override only the hooks that make their network different.
 */
public abstract class SimulatedNetworkAdapter implements PaymentNetworkAdapter {

    private static final String REF_PREFIX = "SIM-";

    private final PaymentNetwork network;

    protected SimulatedNetworkAdapter(PaymentNetwork network) {
        this.network = network;
    }

    @Override
    public PaymentNetwork network() {
        return network;
    }

    @Override
    public NetworkResult authorize(String paymentReference, BigDecimal amount, String currency) {
        Optional<String> rejection = authorizationRejection(amount, currency);
        if (rejection.isPresent()) {
            return NetworkResult.declined(rejection.get());
        }
        return outcome(amount, newReference());
    }

    @Override
    public NetworkResult capture(String externalReference, BigDecimal amount) {
        if (!isKnownReference(externalReference)) {
            return NetworkResult.declined("Unknown authorization reference");
        }
        if (capturesAsynchronously()) {
            return NetworkResult.pending(externalReference);
        }
        return outcome(amount, externalReference);
    }

    @Override
    public NetworkResult refund(String externalReference, BigDecimal amount) {
        if (!isKnownReference(externalReference)) {
            return NetworkResult.declined("Unknown payment reference");
        }
        return outcome(amount, REF_PREFIX + network + "-RF-" + UUID.randomUUID());
    }

    @Override
    public NetworkResult reverse(String externalReference) {
        if (!isKnownReference(externalReference)) {
            return NetworkResult.declined("Unknown authorization reference");
        }
        return NetworkResult.success(externalReference);
    }


    /** Return a decline reason to reject the authorization, or empty to continue. */
    protected Optional<String> authorizationRejection(BigDecimal amount, String currency) {
        return Optional.empty();
    }

    /** True if this network confirms captures later via webhook. */
    protected boolean capturesAsynchronously() {
        return false;
    }


    private NetworkResult outcome(BigDecimal amount, String reference) {
        return switch (cents(amount)) {
            case 1 -> NetworkResult.declined("Declined by issuer (simulated)");
            case 2 -> NetworkResult.pending(reference);
            default -> NetworkResult.success(reference);
        };
    }

    private static int cents(BigDecimal amount) {
        return amount.setScale(2, RoundingMode.DOWN)
                .remainder(BigDecimal.ONE)
                .movePointRight(2)
                .intValue();
    }

    private String newReference() {
        return REF_PREFIX + network + "-" + UUID.randomUUID();
    }

    protected boolean isKnownReference(String reference) {
        return reference != null && reference.startsWith(REF_PREFIX + network);
    }

    @Override
    public NetworkResult status(String externalReference) {
        if (!isKnownReference(externalReference)) {
            return NetworkResult.declined("Unknown reference");
        }
        return NetworkResult.success(externalReference);
    }
}