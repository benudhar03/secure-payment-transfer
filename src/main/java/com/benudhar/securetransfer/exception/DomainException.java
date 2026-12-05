package com.benudhar.securetransfer.exception;

import lombok.Getter;

import java.util.Map;

@Getter
public abstract class DomainException extends RuntimeException {

    private final ErrorCode errorCode;

    protected DomainException(ErrorCode errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    protected DomainException(ErrorCode errorCode, String message, Throwable cause) {
        super(message, cause);
        this.errorCode = errorCode;
    }

    /** Extra fields for the error response. Override where useful. */
    public Map<String, Object> properties() {
        return Map.of();
    }
}