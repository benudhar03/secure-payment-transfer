package com.benudhar.securetransfer.exception;

public class UnsupportedCurrencyException extends DomainException {
        public UnsupportedCurrencyException(String code) {
            super(ErrorCode.UNSUPPORTED_CURRENCY, "Unknown currency code: " + code);
        }
    }