package com.benudhar.securetransfer.ledger;

import jakarta.persistence.*;
import org.hibernate.annotations.Immutable;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Append-only record of a single debit or credit against one account.
 * Every transfer produces exactly two entries (one DEBIT, one CREDIT) that
 * sum to zero. Entries are never updated or deleted.
 */
@Entity
@Immutable
@Table(name = "ledger_entries")
public class LedgerEntry {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "transfer_id", nullable = false, updatable = false)
    private UUID transferId;

    @Column(name = "account_id", nullable = false, updatable = false)
    private Long accountId;

    @Enumerated(EnumType.STRING)
    @Column(name = "entry_type", nullable = false, updatable = false, length = 10)
    private EntryType entryType;

    @Column(nullable = false, updatable = false, precision = 19, scale = 4)
    private BigDecimal amount;

    @Column(nullable = false, updatable = false, length = 3)
    private String currency;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected LedgerEntry() {}

    private LedgerEntry(UUID transferId, Long accountId, EntryType entryType,
                        BigDecimal amount, String currency) {
        this.transferId = Objects.requireNonNull(transferId, "transferId");
        this.accountId = Objects.requireNonNull(accountId, "accountId");
        this.entryType = Objects.requireNonNull(entryType, "entryType");
        this.currency = Objects.requireNonNull(currency, "currency");
        this.amount = Objects.requireNonNull(amount, "amount");
        if (amount.signum() <= 0) {
            throw new IllegalArgumentException("Ledger amount must be positive");
        }
        this.createdAt = Instant.now();
    }

    public static LedgerEntry debit(UUID transferId, Long accountId, BigDecimal amount, String currency) {
        return new LedgerEntry(transferId, accountId, EntryType.DEBIT, amount, currency);
    }

    public static LedgerEntry credit(UUID transferId, Long accountId, BigDecimal amount, String currency) {
        return new LedgerEntry(transferId, accountId, EntryType.CREDIT, amount, currency);
    }

    public Long getId() { return id; }
    public UUID getTransferId() { return transferId; }
    public Long getAccountId() { return accountId; }
    public EntryType getEntryType() { return entryType; }
    public BigDecimal getAmount() { return amount; }
    public String getCurrency() { return currency; }
    public Instant getCreatedAt() { return createdAt; }
}