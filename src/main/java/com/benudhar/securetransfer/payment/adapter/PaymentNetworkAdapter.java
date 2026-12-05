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

    record NetworkResult(Status status, String externalReference, String message) {

        public enum Status { SUCCESS, PENDING, DECLINED }

        public boolean successful() { return status == Status.SUCCESS; }

        public boolean pending() { return status == Status.PENDING; }

        public static NetworkResult success(String externalReference) {
            return new NetworkResult(Status.SUCCESS, externalReference, "Approved");
        }

        public static NetworkResult pending(String externalReference) {
            return new NetworkResult(Status.PENDING, externalReference, "Awaiting confirmation");
        }

        public static NetworkResult declined(String message) {
            return new NetworkResult(Status.DECLINED, null, message);
        }
    }
}
