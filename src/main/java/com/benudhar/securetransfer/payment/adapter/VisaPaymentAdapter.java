package com.benudhar.securetransfer.payment.adapter;

import com.benudhar.securetransfer.payment.enums.PaymentNetwork;
import org.springframework.stereotype.Component;

@Component
public class VisaPaymentAdapter extends AbstractSimulatedNetworkAdapter {
    @Override
    public PaymentNetwork network() {
        return PaymentNetwork.VISA;
    }
}
