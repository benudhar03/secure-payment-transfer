package com.benudhar.securetransfer.payment.service;


import com.benudhar.securetransfer.webhook.enums.WebhookEventRequest;

public interface ProviderPaymentEventHandler {

    void processProviderEvent(WebhookEventRequest event);
}