package com.benudhar.securetransfer.webhook.controller;

import com.benudhar.securetransfer.webhook.dto.WebhookAcknowledgement;
import com.benudhar.securetransfer.webhook.service.WebhookService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/webhooks")
@RequiredArgsConstructor
@Validated
@Tag(name = "Webhooks", description = "Inbound events from payment providers")
public class WebhookController {

    private final WebhookService webhookService;

    /**
     * Receives asynchronous payment events from external providers.
     *
     * The body is bound as a raw String on purpose: signature verification must use
     * the exact bytes received from the provider, not a re-serialized object.
     */
    @PostMapping("/{provider}")
    @Operation(summary = "Receive a provider webhook",
            description = "Verifies the signature, records the event once, and applies it to the payment. "
                    + "Duplicate deliveries are acknowledged with 200 so the provider stops retrying.")
    @ApiResponse(responseCode = "200", description = "Event processed, or already processed earlier")
    @ApiResponse(responseCode = "400", description = "Invalid payload or missing header")
    @ApiResponse(responseCode = "401", description = "Invalid webhook signature")
    @ApiResponse(responseCode = "404", description = "Referenced payment not found")
    public WebhookAcknowledgement receiveWebhook(
            @PathVariable @NotBlank @Size(max = 50) String provider,
            @RequestHeader("X-Webhook-Signature") @NotBlank String signature,
            @RequestHeader(value = "X-Webhook-Timestamp", required = false) String timestamp,
            @RequestBody String rawPayload) {

        return webhookService.processWebhook(provider, signature, timestamp, rawPayload);
    }
}