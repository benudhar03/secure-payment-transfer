package com.benudhar.securetransfer.utils;

import com.benudhar.securetransfer.exception.IdempotencyConflictException;
import com.benudhar.securetransfer.payment.dto.CreatePaymentRequest;
import com.benudhar.securetransfer.payment.entity.Payment;
import org.springframework.stereotype.Component;

import static com.benudhar.securetransfer.constants.ApplicationConstant.MAX_KEY_LENGTH;

@Component
public class ApplicationUtil {

    private ApplicationUtil() {}

    public static String normalizeKey(String key) {
        if (key == null || key.isBlank()) {
            throw new IllegalArgumentException("Idempotency-Key header is required");
        }
        String trimmed = key.trim();
        if (trimmed.length() > MAX_KEY_LENGTH) {
            throw new IllegalArgumentException(
                    "Idempotency-Key must be at most " + MAX_KEY_LENGTH + " characters");
        }
        return trimmed;
    }

    public static void validateIdempotentRequest(Payment existing, CreatePaymentRequest request) {
        boolean sameRequest =
                existing.getMerchantReference().equals(request.merchantReference())
                        && existing.getAmount().compareTo(request.amount()) == 0
                        && existing.getCurrency().equalsIgnoreCase(request.currency())
                        && existing.getNetwork() == request.network();

        if (!sameRequest) {
            throw new IdempotencyConflictException(
                    "Idempotency key was already used with a different payment request");
        }
    }
}
