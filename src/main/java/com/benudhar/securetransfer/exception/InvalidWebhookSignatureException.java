package com.benudhar.securetransfer.exception;

public class InvalidWebhookSignatureException
        extends RuntimeException {

    public InvalidWebhookSignatureException(String message) {
        super(message);
    }
}