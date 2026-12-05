package com.benudhar.securetransfer.payment.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

public record RefundRequest(

        @NotNull(message = "Refund amount is required")
        @DecimalMin(value = "0.01", message = "Refund amount must be greater than zero")
        @Digits(integer = 15, fraction = 2, message = "Refund amount must have at most 2 decimal places")
        BigDecimal amount

) {}