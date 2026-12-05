package com.benudhar.securetransfer.exception;

public class InvalidWebhookEventException
        extends RuntimeException {

    public InvalidWebhookEventException(String message) {
        super(message);
    }

    public InvalidWebhookEventException(
            String message,
            Throwable cause) {
        super(message, cause);
    }
}