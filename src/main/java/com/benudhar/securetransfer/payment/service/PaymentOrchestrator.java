package com.benudhar.securetransfer.payment.service;

import com.benudhar.securetransfer.payment.dto.CreatePaymentRequest;
import com.benudhar.securetransfer.payment.dto.PaymentResponse;
import com.benudhar.securetransfer.payment.enums.PaymentStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class PaymentOrchestrator {

    private final PaymentService paymentService;

    public PaymentResponse pay(String key, CreatePaymentRequest request) {
        PaymentResponse p = paymentService.initiatePayment(key, request);
        if (p.status() == PaymentStatus.INITIATED) p = paymentService.authorizePayment(p.paymentId());
        if (p.status() == PaymentStatus.AUTHORIZED) p = paymentService.capturePayment(p.paymentId(), p.amount());
        return p;
    }
}