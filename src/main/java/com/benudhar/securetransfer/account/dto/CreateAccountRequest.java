package com.benudhar.securetransfer.account.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.util.Locale;

@Schema(description = "Request to open a new account")
public record CreateAccountRequest(

        @Schema(example = "42")
        @NotNull @Positive Long customerId,

        @Schema(example = "ACC0000001001")
        @NotBlank
        @Pattern(regexp = "[A-Z0-9]{8,32}", message = "accountNumber must be 8-32 letters or digits")
        String accountNumber,

        @Schema(example = "INR", description = "ISO 4217 currency code")
        @NotBlank
        @Pattern(regexp = "[A-Z]{3}", message = "currency must be a 3-letter ISO code")
        String currency,

        @Schema(example = "1000.00")
        @NotNull
        @DecimalMin(value = "0.00", message = "openingBalance must not be negative")
        @Digits(integer = 15, fraction = 2, message = "openingBalance allows up to 15 digits and 2 decimals")
        BigDecimal openingBalance) {

    // Normalize before validation so "inr " and "INR" are treated the same.
    public CreateAccountRequest {
        if (accountNumber != null) {
            accountNumber = accountNumber.trim().toUpperCase(Locale.ROOT);
        }
        if (currency != null) {
            currency = currency.trim().toUpperCase(Locale.ROOT);
        }
    }
}