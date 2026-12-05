package com.benudhar.securetransfer.payment.adapter;

import com.benudhar.securetransfer.payment.enums.PaymentNetwork;

import java.math.BigDecimal;

public interface PaymentNetworkAdapter {
    PaymentNetwork network();
    NetworkResult authorize(String paymentId, BigDecimal amount, String currency);
    NetworkResult capture(String externalReference, BigDecimal amount);
    NetworkResult refund(String externalReference, BigDecimal amount);
    NetworkResult reverse(String externalReference);
    NetworkResult status(String externalReference);

    record NetworkResult(boolean successful, boolean pending, String externalReference, String message) {}
}
