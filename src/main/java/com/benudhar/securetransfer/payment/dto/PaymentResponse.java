package com.benudhar.securetransfer.payment.dto;

import com.benudhar.securetransfer.payment.enums.PaymentNetwork;
import com.benudhar.securetransfer.payment.enums.PaymentStatus;
import com.benudhar.securetransfer.payment.entity.Payment;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record PaymentResponse(

        UUID paymentId,
        String merchantReference,
        BigDecimal amount,
        String currency,
        PaymentNetwork network,
        PaymentStatus status,
        String externalReference,
        Instant createdAt,
        Instant updatedAt

) {

    public static PaymentResponse from(Payment payment) {

        return new PaymentResponse(
                payment.getId(),
                payment.getMerchantReference(),
                payment.getAmount(),
                payment.getCurrency(),
                payment.getNetwork(),
                payment.getStatus(),
                payment.getExternalReference(),
                payment.getCreatedAt(),
                payment.getUpdatedAt()
        );
    }
}