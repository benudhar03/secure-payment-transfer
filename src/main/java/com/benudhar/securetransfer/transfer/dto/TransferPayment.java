package com.benudhar.securetransfer.transfer.dto;

import com.benudhar.securetransfer.payment.enums.PaymentNetwork;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

@Schema(description = "How the customer pays for a payment-funded transfer")
public record TransferPayment(

        @Schema(example = "VISA", description = "Card network used to charge the customer")
        @NotNull PaymentNetwork network) {
}