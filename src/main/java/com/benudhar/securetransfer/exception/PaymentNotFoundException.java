package com.benudhar.securetransfer.exception;

import java.util.Map;
import java.util.UUID;

public class PaymentNotFoundException extends DomainException {

    private final UUID paymentId;

    public PaymentNotFoundException(UUID paymentId) {
        super(ErrorCode.PAYMENT_NOT_FOUND, "Payment not found: " + paymentId);
        this.paymentId = paymentId;
    }

    @Override
    public Map<String, Object> properties() {
        return Map.of("paymentId", paymentId);
    }
}