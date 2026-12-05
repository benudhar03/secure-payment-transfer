package com.benudhar.securetransfer.exception;

public class InvalidPaymentStateException extends DomainException {

    public InvalidPaymentStateException(String message) {
        super(ErrorCode.INVALID_PAYMENT_STATE, message);
    }
}