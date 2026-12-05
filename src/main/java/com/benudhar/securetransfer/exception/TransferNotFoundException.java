package com.benudhar.securetransfer.exception;

import java.util.UUID;

public class TransferNotFoundException extends DomainException {
    public TransferNotFoundException(UUID id) {
        super(ErrorCode.TRANSFER_NOT_FOUND, "Transfer not found: " + id);
    }
}