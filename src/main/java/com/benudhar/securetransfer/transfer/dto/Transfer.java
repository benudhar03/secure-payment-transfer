package com.benudhar.securetransfer.transfer.dto;

import com.benudhar.securetransfer.transfer.enums.TransferStatus;
import jakarta.persistence.*;
import lombok.Getter;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

@Entity
@Getter
@Table(name = "transfers")
public class Transfer {

    @Id
    private UUID id;

    @Column(name = "idempotency_key", nullable = false, updatable = false, unique = true, length = 128)
    private String idempotencyKey;

    @Column(name = "from_account_id", nullable = false, updatable = false)
    private Long fromAccountId;

    @Column(name = "to_account_id", nullable = false, updatable = false)
    private Long toAccountId;

    @Column(name = "payment_id", unique = true)
    private UUID paymentId;

    @Column(nullable = false, updatable = false, precision = 19, scale = 4)
    private BigDecimal amount;

    @Column(nullable = false, updatable = false, length = 3)
    private String currency;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private TransferStatus status;

    @Column(updatable = false, length = 255)
    private String description;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected Transfer() {}

    public Transfer(String idempotencyKey, Long fromAccountId, Long toAccountId,
                    BigDecimal amount, String currency, String description) {
        this.idempotencyKey = Objects.requireNonNull(idempotencyKey, "idempotencyKey");
        this.fromAccountId = Objects.requireNonNull(fromAccountId, "fromAccountId");
        this.toAccountId = Objects.requireNonNull(toAccountId, "toAccountId");
        if (fromAccountId.equals(toAccountId)) {
            throw new IllegalArgumentException("Source and destination accounts must differ");
        }
        this.amount = Objects.requireNonNull(amount, "amount");
        if (amount.signum() <= 0) {
            throw new IllegalArgumentException("Amount must be positive");
        }
        this.currency = Objects.requireNonNull(currency, "currency");
        this.description = description;
        this.id = UUID.randomUUID();
        this.status = TransferStatus.PENDING;
        this.createdAt = Instant.now();
    }

    public void markCompleted() {
        if (status != TransferStatus.PENDING) {
            throw new IllegalStateException("Only a PENDING transfer can be completed, was " + status);
        }
        this.status = TransferStatus.COMPLETED;
    }

    public void markPaymentPending() {
        if (status != TransferStatus.PENDING) {
            throw new IllegalStateException(
                    "Only a PENDING transfer can enter payment processing, was " + status
            );
        }
        this.status = TransferStatus.PAYMENT_PENDING;
    }

    public void markCompletedAfterPayment() {
        if (status != TransferStatus.PAYMENT_PENDING) {
            throw new IllegalStateException(
                    "Only a PAYMENT_PENDING transfer can be completed after payment capture, was "
                            + status
            );
        }
        this.status = TransferStatus.COMPLETED;
    }

    public void markFailed() {
        if (status != TransferStatus.PENDING && status != TransferStatus.PAYMENT_PENDING) {
            throw new IllegalStateException("Only a PENDING or PAYMENT_PENDING transfer can fail, was " + status);
        }
        this.status = TransferStatus.FAILED;
    }

    public void attachPayment(UUID newPaymentId) {
        Objects.requireNonNull(newPaymentId, "paymentId");
        if (this.paymentId != null && !this.paymentId.equals(newPaymentId)) {
            throw new IllegalStateException("Transfer " + id + " is already linked to payment " + paymentId);
        }
        this.paymentId = newPaymentId;
    }

    /** A transfer that must wait for its funding payment to be captured before money moves. */
    public static Transfer awaitingPayment(String idempotencyKey, Long fromAccountId, Long toAccountId,
                                           BigDecimal amount, String currency, String description) {
        Transfer transfer = new Transfer(idempotencyKey, fromAccountId, toAccountId, amount, currency, description);
        transfer.status = TransferStatus.PAYMENT_PENDING;
        return transfer;
    }
}