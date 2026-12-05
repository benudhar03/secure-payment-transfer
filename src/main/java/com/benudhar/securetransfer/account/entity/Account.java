package com.benudhar.securetransfer.account.entity;

import com.benudhar.securetransfer.account.dto.AccountStatus;
import com.benudhar.securetransfer.exception.AccountNotActiveException;
import com.benudhar.securetransfer.exception.InsufficientFundsException;
import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;

import java.math.BigDecimal;
import java.sql.Types;
import java.time.Instant;
import java.util.Locale;
import java.util.Objects;

@Entity
@Table(name = "accounts")
public class Account {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Version
    private long version;

    @Column(name = "customer_id", nullable = false, updatable = false)
    private Long customerId;

    @Column(name = "account_number", nullable = false, unique = true, updatable = false, length = 32)
    private String accountNumber;

    @Column(nullable = false, updatable = false, length = 3)
    private String currency;

    @Column(name = "opening_balance", nullable = false, updatable = false, precision = 19, scale = 4)
    private BigDecimal openingBalance;

    @Column(nullable = false, precision = 19, scale = 4)
    private BigDecimal balance;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private AccountStatus status;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected Account() {}

    public Account(Long customerId, String accountNumber, String currency, BigDecimal openingBalance) {
        this.customerId = Objects.requireNonNull(customerId, "customerId");
        if (accountNumber == null || accountNumber.isBlank()) {
            throw new IllegalArgumentException("accountNumber is required");
        }
        this.accountNumber = accountNumber.trim();
        this.currency = Objects.requireNonNull(currency, "currency").trim().toUpperCase(Locale.ROOT);
        if (openingBalance == null || openingBalance.signum() < 0) {
            throw new IllegalArgumentException("openingBalance must be zero or positive");
        }
        this.openingBalance = openingBalance;
        this.balance = openingBalance;
        this.status = AccountStatus.ACTIVE;
        this.createdAt = Instant.now();
    }

    public void debit(BigDecimal amount) {
        requirePositive(amount);
        requireActive();
        if (balance.compareTo(amount) < 0) {
            throw new InsufficientFundsException(id);
        }
        balance = balance.subtract(amount);
    }

    public void credit(BigDecimal amount) {
        requirePositive(amount);
        requireActive();
        balance = balance.add(amount);
    }

    private void requirePositive(BigDecimal amount) {
        if (amount == null || amount.signum() <= 0) {
            throw new IllegalArgumentException("Amount must be positive");
        }
    }

    private void requireActive() {
        if (status != AccountStatus.ACTIVE) {
            throw new AccountNotActiveException(id, status);
        }
    }

    public Long getId() { return id; }
    public Long getCustomerId() { return customerId; }
    public String getAccountNumber() { return accountNumber; }
    public String getCurrency() { return currency; }
    public BigDecimal getOpeningBalance() { return openingBalance; }
    public BigDecimal getBalance() { return balance; }
    public AccountStatus getStatus() { return status; }
    public Instant getCreatedAt() { return createdAt; }
}