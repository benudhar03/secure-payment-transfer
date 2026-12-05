package com.benudhar.securetransfer.account.dto;

import com.benudhar.securetransfer.account.entity.Account;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.Instant;

@Schema(description = "A customer account")
public record AccountResponse(
        Long id,
        Long customerId,
        String accountNumber,
        String currency,
        BigDecimal balance,
        AccountStatus status,
        Instant createdAt) {

    public static AccountResponse from(Account a) {
        return new AccountResponse(
                a.getId(),
                a.getCustomerId(),
                a.getAccountNumber(),
                a.getCurrency(),
                a.getBalance(),
                a.getStatus(),
                a.getCreatedAt());
    }
}