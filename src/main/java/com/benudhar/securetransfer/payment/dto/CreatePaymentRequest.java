package com.benudhar.securetransfer.payment.dto;

import com.benudhar.securetransfer.payment.enums.PaymentNetwork;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import com.benudhar.securetransfer.payment.enums.CaptureMode;
import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;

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
        PaymentNetwork network,

        @Schema(description = "Optional. AUTOMATIC (default) authorizes and captures in one call; "
                + "MANUAL stops after authorization so it can be captured later. "
                + "Not stored, so a retry should send the same value.",
                example = "AUTOMATIC")
        CaptureMode captureMode

) {
        /** Existing callers that never set a capture mode keep working and get AUTOMATIC. */
        public CreatePaymentRequest(String merchantReference, BigDecimal amount,
                                    String currency, PaymentNetwork network) {
                this(merchantReference, amount, currency, network, null);
        }

        @JsonIgnore
        @Schema(hidden = true)
        public boolean isAutoCapture() {
                return captureMode != CaptureMode.MANUAL;
        }
}