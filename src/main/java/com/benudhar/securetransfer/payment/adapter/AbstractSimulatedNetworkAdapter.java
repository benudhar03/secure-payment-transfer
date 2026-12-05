package com.benudhar.securetransfer.payment.adapter;

import java.math.BigDecimal;
import java.util.UUID;

public abstract class AbstractSimulatedNetworkAdapter implements PaymentNetworkAdapter {
    @Override
    public NetworkResult authorize(String paymentId, BigDecimal amount, String currency) {
        // Demo rule: amounts ending in .99 are declined; all other requests are approved.
        if (amount.remainder(BigDecimal.ONE).compareTo(new BigDecimal("0.99")) == 0) {
            return new NetworkResult(false, false, null, "SIMULATED_DECLINE");
        }
        return new NetworkResult(true, false, "EXT-" + UUID.randomUUID(), "AUTHORIZED");
    }

    @Override
    public NetworkResult capture(String externalReference, BigDecimal amount) {
        return new NetworkResult(true, false, externalReference, "CAPTURED");
    }

    @Override
    public NetworkResult refund(String externalReference, BigDecimal amount) {
        return new NetworkResult(true, false, externalReference, "REFUNDED");
    }

    @Override
    public NetworkResult reverse(String externalReference) {
        return new NetworkResult(true, false, externalReference, "REVERSED");
    }

    @Override
    public NetworkResult status(String externalReference) {
        return new NetworkResult(true, false, externalReference, "STATUS_CONFIRMED");
    }
}
