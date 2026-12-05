package com.benudhar.securetransfer.transfer.dto;

import com.benudhar.securetransfer.transfer.enums.TransferStatus;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Schema(description = "A funds transfer between two accounts")
public record TransferResponse(
        UUID transferId,
        Long fromAccountId,
        Long toAccountId,
        BigDecimal amount,
        String currency,
        TransferStatus status,
        Instant createdAt) {

    public static TransferResponse from(Transfer t) {
        return new TransferResponse(
                t.getId(),
                t.getFromAccountId(),
                t.getToAccountId(),
                t.getAmount(),
                t.getCurrency(),
                t.getStatus(),
                t.getCreatedAt());
    }
}