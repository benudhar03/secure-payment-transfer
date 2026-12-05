package com.benudhar.securetransfer.exception;

import com.benudhar.securetransfer.payment.enums.PaymentNetwork;

import java.util.Map;
import java.util.UUID;

public class UnsupportedPaymentNetworkException extends DomainException {

    private final PaymentNetwork network;

    public UnsupportedPaymentNetworkException(PaymentNetwork network) {
        super(ErrorCode.UNSUPPORTED_PAYMENT_NETWORK,
                "No payment adapter configured for network: " + network);
        this.network = network;
    }

    @Override
    public Map<String, Object> properties() {
        return Map.of("network", network);
    }
}



