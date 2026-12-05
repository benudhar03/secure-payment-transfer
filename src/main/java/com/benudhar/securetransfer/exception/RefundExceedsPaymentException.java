package com.benudhar.securetransfer.exception;

import java.math.BigDecimal;
import java.util.UUID;

public class RefundExceedsPaymentException extends DomainException {

    public RefundExceedsPaymentException(UUID paymentId, BigDecimal requested, BigDecimal remaining) {
        super(ErrorCode.REFUND_EXCEEDS_PAYMENT,
                "Refund of " + requested + " exceeds remaining refundable amount "
                        + remaining + " for payment " + paymentId);
    }
}