package com.benudhar.securetransfer.payment.adapter;

import com.benudhar.securetransfer.payment.enums.PaymentNetwork;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.Optional;

@Component
@ConditionalOnProperty(prefix = "payment.gateway.simulator", name = "enabled", havingValue = "true")
public class RupayPaymentAdapter extends SimulatedNetworkAdapter {

    public RupayPaymentAdapter() {
        super(PaymentNetwork.RUPAY);
    }

    /** RuPay only supports INR. */
    @Override
    protected Optional<String> authorizationRejection(BigDecimal amount, String currency) {
        return "INR".equalsIgnoreCase(currency)
                ? Optional.empty()
                : Optional.of("RuPay supports INR only (simulated)");
    }

}