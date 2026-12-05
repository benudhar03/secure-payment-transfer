package com.benudhar.securetransfer.payment.adapter;

import com.benudhar.securetransfer.payment.enums.PaymentNetwork;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(prefix = "payment.gateway.simulator", name = "enabled", havingValue = "true")
public class DiscoverPaymentAdapter extends SimulatedNetworkAdapter  {

    protected DiscoverPaymentAdapter(PaymentNetwork network) {
        super(PaymentNetwork.DISCOVER);
    }
    /** Simulates delayed settlement: captures are confirmed later via webhook. */
    @Override
    protected boolean capturesAsynchronously() {
        return true;
    }

}
