package com.benudhar.securetransfer.webhook;

import com.benudhar.securetransfer.webhook.dto.WebhookAcknowledgement;
import com.benudhar.securetransfer.webhook.service.WebhookService;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.ResponseEntity;

@RestController
@RequestMapping("/api/webhooks")
@RequiredArgsConstructor
public class WebhookController {

    private final WebhookService webhookService;

    /**
     * Receives asynchronous payment events from external providers.
     *
     * Important:
     * We pass the raw request body to the service because signature
     * verification must use the exact payload received from the provider.
     */
    @PostMapping("/{provider}")
    public ResponseEntity<WebhookAcknowledgement> receiveWebhook(
            @PathVariable @NotBlank String provider,
            @RequestHeader("X-Webhook-Signature") String signature,
            @RequestHeader(value = "X-Webhook-Timestamp", required = false) String timestamp,
            @RequestBody String rawPayload) {

        WebhookAcknowledgement acknowledgement =
                webhookService.processWebhook(provider, signature, timestamp, rawPayload);
        return ResponseEntity.status(HttpStatus.OK).body(acknowledgement);
    }
}
