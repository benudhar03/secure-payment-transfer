package com.benudhar.securetransfer.refund;

import jakarta.persistence.*;
import lombok.Getter;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Getter
@Entity
@Table(name = "refunds")
public class Refund {

    @Id
    private UUID id;

    @Column(name = "payment_id", nullable = false, updatable = false)
    private UUID paymentId;

    @Column(nullable = false, updatable = false, precision = 19, scale = 4)
    private BigDecimal amount;

    @Column(nullable = false, length = 30)
    private String status;

    @Column(name = "external_reference", length = 100)
    private String externalReference;

    @Column(name = "idempotency_key", updatable = false, length = 128)
    private String idempotencyKey;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected Refund() {}

    public Refund(UUID paymentId, BigDecimal amount, String status,
                  String externalReference, String idempotencyKey) {
        this.id = UUID.randomUUID();
        this.paymentId = paymentId;
        this.amount = amount;
        this.status = status;
        this.externalReference = externalReference;
        this.idempotencyKey = idempotencyKey;
        this.createdAt = Instant.now();
    }

    /** Records the provider's answer for a refund that was created as PENDING. */
    public void complete(String newStatus, String newExternalReference) {
        this.status = newStatus;
        this.externalReference = newExternalReference;
    }
}