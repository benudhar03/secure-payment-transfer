package com.benudhar.securetransfer.payment.dto;

import com.benudhar.securetransfer.refund.Refund;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record RefundResponse(
        UUID refundId,
        UUID paymentId,
        BigDecimal amount,
        String currency,
        String status,
        Instant createdAt
) {
    public static RefundResponse from(Refund refund) {

        return new RefundResponse(
                refund.getId(), refund.getPaymentId(),
                refund.getAmount(), refund.getExternalReference(),
                refund.getStatus(), refund.getCreatedAt());

    }
}

