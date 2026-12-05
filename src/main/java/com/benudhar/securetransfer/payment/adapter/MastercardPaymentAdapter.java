package com.benudhar.securetransfer.payment.adapter;

import com.benudhar.securetransfer.payment.enums.PaymentNetwork;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(prefix = "payment.gateway.simulator", name = "enabled", havingValue = "true")
public class MastercardPaymentAdapter extends SimulatedNetworkAdapter {

    public MastercardPaymentAdapter() {
        super(PaymentNetwork.MASTERCARD);
    }
}
