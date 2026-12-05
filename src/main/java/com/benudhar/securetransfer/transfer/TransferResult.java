package com.benudhar.securetransfer.transfer;

import com.benudhar.securetransfer.transfer.dto.TransferResponse;
import java.util.Objects;

/**
 * Outcome of a transfer request. Internal to the service and controller;
 * never serialized to the client.
 *
 * @param response the transfer details returned to the client
 * @param replayed true if an earlier request with the same Idempotency-Key
 *                 already created this transfer
 */
public record TransferResult(TransferResponse response, boolean replayed) {

    public TransferResult {
        Objects.requireNonNull(response, "response");
    }

    public static TransferResult created(TransferResponse response) {
        return new TransferResult(response, false);
    }

    public static TransferResult replay(TransferResponse response) {
        return new TransferResult(response, true);
    }
}