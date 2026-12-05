package com.benudhar.securetransfer.exception;

import java.time.Instant;

public record ApiErrorResponse(
        Instant timestamp,
        int status,
        String errorCode,
        String message
) {
}