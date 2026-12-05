package com.benudhar.securetransfer.webhook.repository;


import com.benudhar.securetransfer.webhook.entity.WebhookEvent;
import com.benudhar.securetransfer.webhook.enums.WebhookEventStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface WebhookEventRepository extends JpaRepository<WebhookEvent, Long> {

    boolean existsByProviderAndEventId(String provider, String eventId);

    Optional<WebhookEvent> findByProviderAndEventId(
            String provider,
            String eventId
    );

    List<WebhookEvent> findByStatus(WebhookEventStatus status);

    List<WebhookEvent> findByPaymentReferenceOrderByReceivedAtDesc(
            String paymentReference
    );
}