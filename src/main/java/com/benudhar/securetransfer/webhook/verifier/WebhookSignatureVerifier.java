package com.benudhar.securetransfer.webhook.verifier;

public interface WebhookSignatureVerifier {

    /**
     * Verifies the authenticity of an incoming provider webhook.
     *
     * @param provider   Payment provider identifier
     * @param signature  Signature received in the request header
     * @param timestamp Timestamp used for replay protection
     * @param rawPayload Original webhook request body
     */
    void verify(String provider, String signature, String timestamp, String rawPayload);
}