package com.benudhar.securetransfer.payment.adapter;

import com.benudhar.securetransfer.payment.enums.PaymentNetwork;
import org.springframework.stereotype.Component;

@Component
public class MastercardPaymentAdapter extends AbstractSimulatedNetworkAdapter {
    @Override
    public PaymentNetwork network() {
        return PaymentNetwork.MASTERCARD;
    }
}
