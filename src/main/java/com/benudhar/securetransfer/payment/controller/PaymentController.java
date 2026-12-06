package com.benudhar.securetransfer.payment.controller;

import com.benudhar.securetransfer.payment.dto.*;
import com.benudhar.securetransfer.payment.enums.PaymentStatus;
import com.benudhar.securetransfer.payment.service.PaymentOrchestrator;
import com.benudhar.securetransfer.payment.service.PaymentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.UUID;

import static com.benudhar.securetransfer.constants.ApplicationConstant.IDEMPOTENCY_KEY;
import static com.benudhar.securetransfer.constants.ApplicationConstant.MAX_KEY_LENGTH;

@RestController
@RequestMapping("/api/v1/payments")
@RequiredArgsConstructor
@Validated
@Tag(name = "Payments")
public class PaymentController {


    private final PaymentService paymentService;
    private final PaymentOrchestrator paymentOrchestrator;

    @PostMapping
    @Operation(summary = "Initiate and process a payment (idempotent)")
    @ApiResponse(responseCode = "201", description = "Payment captured (or authorized when captureMode is MANUAL)")
    @ApiResponse(responseCode = "202", description = "Payment pending, final status arrives by webhook")
    @ApiResponse(responseCode = "402", description = "Payment failed or reversed, the customer was not charged")
    @ApiResponse(responseCode = "422", description = "Idempotency-Key reused with a different request")
    public ResponseEntity<PaymentResponse> initiatePayment(
            @Parameter(description = "Unique key per client request, e.g. a UUID", required = true)
            @RequestHeader(IDEMPOTENCY_KEY) @NotBlank @Size(max = MAX_KEY_LENGTH) String idempotencyKey,
            @Valid @RequestBody CreatePaymentRequest request) {

        PaymentResponse payment = paymentOrchestrator.pay(idempotencyKey, request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequestUri()
                .path("/{paymentId}")
                .buildAndExpand(payment.paymentId())
                .toUri();
        return ResponseEntity.status(httpStatusFor(payment.status()))
                .location(location)
                .body(payment);
    }

    @GetMapping("/{paymentId}")
    @Operation(summary = "Get payment details")
    @ApiResponse(responseCode = "404", description = "Payment not found")
    public PaymentResponse getPayment(@PathVariable UUID paymentId) {
        return paymentService.getPayment(paymentId);
    }

    @PostMapping("/{paymentId}/authorize")
    @Operation(summary = "Authorize a payment")
    @ApiResponse(responseCode = "409", description = "Payment is not in a state that can be authorized")
    public PaymentResponse authorizePayment(@PathVariable UUID paymentId) {
        return paymentService.authorizePayment(paymentId);
    }

    @PostMapping("/{paymentId}/capture")
    @Operation(summary = "Capture an authorized payment")
    @ApiResponse(responseCode = "409", description = "Payment is not authorized or amount exceeds authorization")
    public PaymentResponse capturePayment(@PathVariable UUID paymentId,
                                          @Valid @RequestBody CapturePaymentRequest request) {
        return paymentService.capturePayment(paymentId, request.amount());
    }

    @PostMapping("/{paymentId}/reverse")
    @Operation(summary = "Reverse an authorized (not yet captured) payment")
    @ApiResponse(responseCode = "409", description = "Payment cannot be reversed in its current state")
    public PaymentResponse reversePayment(@PathVariable UUID paymentId) {
        return paymentService.reversePayment(paymentId);
    }

    @PostMapping("/{paymentId}/refunds")
    @Operation(summary = "Refund a captured payment (idempotent)")
    @ApiResponse(responseCode = "201", description = "Refund created")
    public ResponseEntity<RefundResponse> refundPayment(@PathVariable UUID paymentId,
                                                        @RequestHeader(IDEMPOTENCY_KEY) @NotBlank @Size(max = MAX_KEY_LENGTH) String idempotencyKey,
                                                        @Valid @RequestBody RefundRequest request) {

        RefundResponse refund = paymentService.refundPayment(paymentId, idempotencyKey, request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequestUri()
                .path("/{refundId}")
                .buildAndExpand(refund.refundId())
                .toUri();
        return ResponseEntity.created(location).body(refund);
    }

    private static HttpStatus httpStatusFor(PaymentStatus status) {
        return switch (status) {
            case CAPTURED, AUTHORIZED -> HttpStatus.CREATED;
            case PENDING -> HttpStatus.ACCEPTED;
            case FAILED, REVERSED -> HttpStatus.PAYMENT_REQUIRED;
            default -> HttpStatus.OK;
        };
    }
}