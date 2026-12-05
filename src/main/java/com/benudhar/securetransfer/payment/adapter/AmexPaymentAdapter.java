package com.benudhar.securetransfer.payment.adapter;

import com.benudhar.securetransfer.payment.enums.PaymentNetwork;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.Optional;

@Component
@ConditionalOnProperty(prefix = "payment.gateway.simulator", name = "enabled", havingValue = "true")
public class AmexPaymentAdapter extends SimulatedNetworkAdapter {

    public AmexPaymentAdapter() {
        super(PaymentNetwork.AMEX);
    }

    /** Simulates a per-transaction limit. */
    @Override
    protected Optional<String> authorizationRejection(BigDecimal amount, String currency) {
        return amount.compareTo(new BigDecimal("100000")) > 0
                ? Optional.of("Amount exceeds network limit (simulated)")
                : Optional.empty();
    }
}