package com.benudhar.securetransfer.webhook.verifier;

import com.benudhar.securetransfer.exception.InvalidWebhookSignatureException;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;

@Component
public class HmacWebhookSignatureVerifier implements WebhookSignatureVerifier {

    private static final String HMAC_SHA256 = "HmacSHA256";

    private static final long MAX_TIMESTAMP_AGE_SECONDS = 300;

    // Local simulator secrets only.
    // Load provider secrets from secure configuration in production.
    private final Map<String, String> providerSecrets = Map.of(
            "VISA", "local-visa-webhook-secret",
            "MASTERCARD", "local-mastercard-webhook-secret",
            "AMEX", "local-amex-webhook-secret",
            "DISCOVER", "local-discover-webhook-secret",
            "RUPAY", "local-rupay-webhook-secret"
    );

    @Override
    public void verify(String provider, String signature, String timestamp, String rawPayload) {

        if (signature == null || timestamp == null || rawPayload == null) {
            throw new InvalidWebhookSignatureException(
                    "Missing webhook signature information"
            );
        }
        String secret = providerSecrets.get(provider.toUpperCase());
        if (secret == null) {
            throw new InvalidWebhookSignatureException(
                    "Unsupported webhook provider"
            );
        }
        long timestampSeconds;
        try {
            timestampSeconds = Long.parseLong(timestamp);
        } catch (NumberFormatException exception) {
            throw new InvalidWebhookSignatureException(
                    "Invalid webhook timestamp"
            );
        }

        long currentTimestamp = Instant.now().getEpochSecond();

        if (Math.abs(currentTimestamp - timestampSeconds)
                > MAX_TIMESTAMP_AGE_SECONDS) {

            throw new InvalidWebhookSignatureException(
                    "Webhook timestamp expired"
            );
        }

        try {
            String message = timestamp + "." + rawPayload;

            Mac mac = Mac.getInstance(HMAC_SHA256);

            SecretKeySpec key = new SecretKeySpec(
                    secret.getBytes(StandardCharsets.UTF_8),
                    HMAC_SHA256
            );

            mac.init(key);

            byte[] expectedSignature = mac.doFinal(
                    message.getBytes(StandardCharsets.UTF_8)
            );

            byte[] receivedSignature =
                    Base64.getDecoder().decode(signature);

            boolean valid = MessageDigest.isEqual(
                    expectedSignature,
                    receivedSignature
            );

            if (!valid) {
                throw new InvalidWebhookSignatureException(
                        "Webhook signature verification failed"
                );
            }

        } catch (IllegalArgumentException exception) {
            throw new InvalidWebhookSignatureException(
                    "Invalid webhook signature encoding"
            );
        } catch (InvalidWebhookSignatureException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new InvalidWebhookSignatureException(
                    "Unable to verify webhook signature"
            );
        }
    }
}