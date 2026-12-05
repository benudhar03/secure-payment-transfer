
package com.benudhar.securetransfer.payment;

import com.benudhar.securetransfer.payment.dto.CreatePaymentRequest;
import com.benudhar.securetransfer.payment.dto.PaymentResponse;
import com.benudhar.securetransfer.payment.dto.RefundRequest;
import com.benudhar.securetransfer.payment.dto.RefundResponse;
import com.benudhar.securetransfer.payment.service.PaymentService;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import lombok.RequiredArgsConstructor;

import org.springframework.http.HttpStatus;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.UUID;

@RestController
@RequestMapping("/api/payments")
@RequiredArgsConstructor
@Validated
public class PaymentController {

    private final PaymentService paymentService;


    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public PaymentResponse initiate(@RequestHeader("Idempotency-Key") @NotBlank String idempotencyKey,
                                    @Valid @RequestBody CreatePaymentRequest request) {
        return paymentService.initiate(idempotencyKey, request);
    }

    /**
     * Authorizes an existing payment.
     */
    @PostMapping("/{paymentId}/authorize")
    public PaymentResponse authorize(@PathVariable UUID paymentId) {
        return paymentService.authorize(paymentId);
    }

    /**
     * Captures an authorized payment.
     */
    @PostMapping("/{paymentId}/capture")
    public PaymentResponse capture(@PathVariable UUID paymentId,
            @RequestParam @NotNull @DecimalMin("0.01") @Digits(integer = 15, fraction = 2) BigDecimal amount) {
        return paymentService.capture(paymentId, amount);
    }

    /**
     * Initiates a refund for an existing payment.
     */
    @PostMapping("/{paymentId}/refunds")
    @ResponseStatus(HttpStatus.CREATED)
    public RefundResponse refund(@PathVariable UUID paymentId, @Valid @RequestBody RefundRequest request) {
        return paymentService.refund(paymentId, request);
    }

    /**
     * Reverses an authorized payment.
     */
    @PostMapping("/{paymentId}/reverse")
    public PaymentResponse reverse(@PathVariable UUID paymentId) {
        return paymentService.reverse(paymentId);
    }

    /**
     * Retrieves payment details.
     */
    @GetMapping("/{paymentId}")
    public PaymentResponse getPayment(@PathVariable UUID paymentId) {
        return paymentService.get(paymentId);
    }
}
