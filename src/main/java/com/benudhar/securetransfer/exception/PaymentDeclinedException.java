package com.benudhar.securetransfer.exception;

/** The provider refused an operation (capture, reversal). Not a state conflict. */
public class PaymentDeclinedException extends DomainException {

    public PaymentDeclinedException(String message) {
        super(ErrorCode.PAYMENT_DECLINED, message);
    }
}