package com.benudhar.securetransfer.payment.enums;

public enum CaptureMode {
    /** Authorize and capture in one request (default). */
    AUTOMATIC,
    /** Authorize only; the merchant captures later via /capture. */
    MANUAL
}