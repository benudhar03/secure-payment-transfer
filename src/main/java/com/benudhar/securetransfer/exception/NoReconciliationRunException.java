package com.benudhar.securetransfer.exception;

public class NoReconciliationRunException extends RuntimeException {

    public NoReconciliationRunException() {
        super("No reconciliation run has been performed yet.");
    }
}
