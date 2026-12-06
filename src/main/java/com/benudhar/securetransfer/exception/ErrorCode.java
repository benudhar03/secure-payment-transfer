package com.benudhar.securetransfer.exception;

import org.springframework.http.HttpStatus;

public enum ErrorCode {

    PAYMENT_DECLINED(HttpStatus.UNPROCESSABLE_ENTITY, "Payment declined"),
    INVALID_WEBHOOK_SIGNATURE(HttpStatus.UNAUTHORIZED, "Invalid webhook signature"),
    NO_RECONCILIATION_RUN(HttpStatus.NOT_FOUND, "No reconciliation run found"),
    IDEMPOTENCY_CONFLICT(HttpStatus.CONFLICT, "Idempotency conflict"),
    INVALID_PAYMENT_STATE(HttpStatus.UNPROCESSABLE_ENTITY, "Invalid payment state"),
    ACCOUNT_NOT_ACTIVE(HttpStatus.UNPROCESSABLE_ENTITY, "Account not active"),
    ACCOUNT_NUMBER_EXISTS(HttpStatus.CONFLICT, "Account number already exists"),
    UNSUPPORTED_CURRENCY(HttpStatus.UNPROCESSABLE_ENTITY, "Unsupported currency"),
    PAYMENT_NOT_FOUND(HttpStatus.NOT_FOUND, "Payment not found"),
    TRANSFER_NOT_FOUND(HttpStatus.NOT_FOUND, "Transfer not found"),
    ACCOUNT_NOT_FOUND(HttpStatus.NOT_FOUND, "Account not found"),
    UNSUPPORTED_PAYMENT_NETWORK(HttpStatus.UNPROCESSABLE_ENTITY, "Unsupported payment network"),
    INSUFFICIENT_FUNDS(HttpStatus.UNPROCESSABLE_ENTITY, "Insufficient funds"),
    REFUND_EXCEEDS_PAYMENT(HttpStatus.UNPROCESSABLE_ENTITY, "Refund exceeds payment amount"),
    IDEMPOTENCY_KEY_REUSED(HttpStatus.UNPROCESSABLE_ENTITY, "Idempotency key reused with a different request");

    private final HttpStatus status;
    private final String title;

    ErrorCode(HttpStatus status, String title) {
        this.status = status;
        this.title = title;
    }

    public HttpStatus status() { return status; }
    public String title() { return title; }

    /** e.g. INSUFFICIENT_FUNDS -> insufficient-funds */
    public String slug() { return name().toLowerCase().replace('_', '-'); }
}