package com.benudhar.securetransfer.payment.service;

import com.benudhar.securetransfer.exception.InvalidPaymentStateException;
import com.benudhar.securetransfer.payment.enums.PaymentStatus;

import java.util.Arrays;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

import static com.benudhar.securetransfer.payment.enums.PaymentStatus.*;

/** Single source of truth for which payment status changes are legal. */
public final class PaymentStateMachine {

    private static final Map<PaymentStatus, Set<PaymentStatus>> ALLOWED = new EnumMap<>(PaymentStatus.class);

    static {
        allow(INITIATED, AUTHORIZING, AUTHORIZED, FAILED);
        allow(AUTHORIZING, AUTHORIZED, PENDING, FAILED);
        allow(PENDING, AUTHORIZED, CAPTURED, REVERSED, FAILED);
        allow(AUTHORIZED, CAPTURING, CAPTURED, REVERSING, REVERSED);
        allow(CAPTURING, CAPTURED, PENDING, AUTHORIZED);
        allow(REVERSING, REVERSED, PENDING, AUTHORIZED);
        allow(CAPTURED, REFUND_PENDING, PARTIALLY_REFUNDED, REFUNDED);
        allow(PARTIALLY_REFUNDED, REFUND_PENDING, PARTIALLY_REFUNDED, REFUNDED);
        allow(REFUND_PENDING, CAPTURED, PARTIALLY_REFUNDED, REFUNDED);
        // FAILED, REVERSED and REFUNDED are terminal: no outgoing transitions.
    }

    private PaymentStateMachine() {}

    private static void allow(PaymentStatus from, PaymentStatus... to) {
        ALLOWED.put(from, EnumSet.copyOf(Arrays.asList(to)));
    }

    public static boolean canTransition(PaymentStatus from, PaymentStatus to) {
        return ALLOWED.getOrDefault(from, Set.of()).contains(to);
    }

    public static void require(PaymentStatus from, PaymentStatus to) {
        if (!canTransition(from, to)) {
            throw new InvalidPaymentStateException(
                    "Payment cannot move from " + from + " to " + to);
        }
    }
}