package com.benudhar.securetransfer.exception;

public class IdempotencyConflictException extends DomainException {

    public IdempotencyConflictException(String message) {
        super(ErrorCode.IDEMPOTENCY_CONFLICT, message);
    }
}