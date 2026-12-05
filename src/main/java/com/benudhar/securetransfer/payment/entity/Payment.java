package com.benudhar.securetransfer.payment.entity;

import com.benudhar.securetransfer.payment.enums.PaymentNetwork;
import com.benudhar.securetransfer.payment.enums.PaymentStatus;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "payments")
public class Payment {
    @Id
    private UUID id;

    @Column(name = "idempotency_key", nullable = false, unique = true, length = 100)
    private String idempotencyKey;

    @Column(name = "merchant_reference", nullable = false, length = 100)
    private String merchantReference;

    @Column(nullable = false, precision = 19, scale = 4)
    private BigDecimal amount;

    @Column(name = "captured_amount", nullable = false, precision = 19, scale = 4)
    private BigDecimal capturedAmount = BigDecimal.ZERO;

    @Column(nullable = false, length = 3)
    private String currency;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private PaymentNetwork network;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private PaymentStatus status;

    @Column(name = "external_reference", length = 100)
    private String externalReference;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Payment() {}

    public Payment(String key, String merchantReference, BigDecimal amount, String currency, PaymentNetwork network) {
        this.id = UUID.randomUUID();
        this.idempotencyKey = key;
        this.merchantReference = merchantReference;
        this.amount = amount;
        this.currency = currency.toUpperCase();
        this.network = network;
        this.status = PaymentStatus.INITIATED;
        this.createdAt = Instant.now();
        this.updatedAt = this.createdAt;
    }

    public void authorize(String externalReference) {
        this.externalReference = externalReference;
        this.status = PaymentStatus.AUTHORIZED;
        this.updatedAt = Instant.now();
    }

    public void capture(BigDecimal amount) { this.capturedAmount = amount; this.status = PaymentStatus.CAPTURED; this.updatedAt = Instant.now(); }
    public void fail() { this.status = PaymentStatus.FAILED; this.updatedAt = Instant.now(); }
    public void reverse() { this.status = PaymentStatus.REVERSED; this.updatedAt = Instant.now(); }
    public void setStatus(PaymentStatus status) { this.status = status; this.updatedAt = Instant.now(); }

    public UUID getId() { return id; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public String getMerchantReference() { return merchantReference; }
    public BigDecimal getAmount() { return amount; }
    public BigDecimal getCapturedAmount() { return capturedAmount; }
    public String getCurrency() { return currency; }
    public PaymentNetwork getNetwork() { return network; }
    public PaymentStatus getStatus() { return status; }
    public String getExternalReference() { return externalReference; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
