package com.benudhar.securetransfer.transfer.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.util.Locale;

import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;


@Schema(description = "Request to move funds between two accounts")
public record TransferRequest(

        @Schema(example = "1001")
        @NotNull @Positive Long fromAccountId,

        @Schema(example = "2002")
        @NotNull @Positive Long toAccountId,

        @Schema(example = "250.00")
        @NotNull
        @DecimalMin(value = "0.01", message = "amount must be at least 0.01")
        @Digits(integer = 15, fraction = 2, message = "amount allows up to 15 digits and 2 decimals")
        BigDecimal amount,

        @Schema(example = "INR", description = "ISO 4217 currency code")
        @NotBlank
        @Pattern(regexp = "[A-Z]{3}", message = "currency must be a 3-letter ISO code")
        String currency,

        @Schema(example = "Rent for December")
        @Size(max = 255) String description,

        @Schema(description = "Optional. When present, the customer is charged first and the money moves "
                + "once the payment is captured. When absent, the amount is debited from the source account.")
        @Valid TransferPayment payment) {

    // Normalize input so "inr " and "INR" are treated the same.
    public TransferRequest {
        if (currency != null) {
            currency = currency.trim().toUpperCase(Locale.ROOT);
        }
        if (description != null) {
            description = description.trim();
        }
    }

    /** Internal transfer, funded from the source account (no payment). */
    public TransferRequest(Long fromAccountId, Long toAccountId, BigDecimal amount,
                           String currency, String description) {
        this(fromAccountId, toAccountId, amount, currency, description, null);
    }

    @JsonIgnore
    @AssertTrue(message = "fromAccountId and toAccountId must be different")
    public boolean isDifferentAccounts() {
        return fromAccountId == null || toAccountId == null
                || !fromAccountId.equals(toAccountId);
    }
}