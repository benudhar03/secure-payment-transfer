package com.benudhar.securetransfer.payment.dto;

import com.benudhar.securetransfer.payment.enums.PaymentNetwork;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;

public record CreatePaymentRequest(

        @NotBlank(message = "Merchant reference is required")
        @Size(max = 100, message = "Merchant reference cannot exceed 100 characters")
        String merchantReference,

        @NotNull(message = "Payment amount is required")
        @DecimalMin(value = "0.01", message = "Payment amount must be greater than zero")
        @Digits(integer = 15, fraction = 2, message = "Amount must have at most 2 decimal places")
        BigDecimal amount,

        @NotBlank(message = "Currency is required")
        @Pattern(regexp = "^[A-Za-z]{3}$", message = "Currency must be a valid 3-letter format")
        String currency,

        @NotNull(message = "Payment network is required")
        PaymentNetwork network

) {}