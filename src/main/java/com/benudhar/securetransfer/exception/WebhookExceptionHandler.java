package com.benudhar.securetransfer.exception;

import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.time.Instant;

@RestControllerAdvice
@Slf4j
public class WebhookExceptionHandler {

    /**
     * Handles invalid or unverifiable webhook signatures.
     */
    @ExceptionHandler(InvalidWebhookSignatureException.class)
    public ResponseEntity<ApiErrorResponse> handleInvalidSignature(
            InvalidWebhookSignatureException exception) {

        log.warn("Webhook signature verification failed: {}",
                exception.getMessage());

        return buildResponse(
                HttpStatus.UNAUTHORIZED,
                "INVALID_WEBHOOK_SIGNATURE",
                exception.getMessage()
        );
    }

    /**
     * Handles malformed or invalid webhook events.
     */
    @ExceptionHandler(InvalidWebhookEventException.class)
    public ResponseEntity<ApiErrorResponse> handleInvalidEvent(
            InvalidWebhookEventException exception) {

        log.warn("Invalid webhook event: {}", exception.getMessage());

        return buildResponse(
                HttpStatus.BAD_REQUEST,
                "INVALID_WEBHOOK_EVENT",
                exception.getMessage()
        );
    }

    /**
     * Handles unexpected processing failures.
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiErrorResponse> handleUnexpectedException(
            Exception exception) {

        log.error("Unexpected webhook processing failure", exception);

        return buildResponse(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "WEBHOOK_PROCESSING_FAILED",
                "Unable to process webhook at this time"
        );
    }

    private ResponseEntity<ApiErrorResponse> buildResponse(
            HttpStatus status,
            String errorCode,
            String message) {

        ApiErrorResponse response = new ApiErrorResponse(
                Instant.now(),
                status.value(),
                errorCode,
                message
        );

        return ResponseEntity.status(status).body(response);
    }

    @ExceptionHandler(TransferNotFoundException.class)
    public ProblemDetail handleTransferNotFound(TransferNotFoundException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, ex.getMessage());
        problem.setTitle("Transfer not found");
        return problem;
    }
}