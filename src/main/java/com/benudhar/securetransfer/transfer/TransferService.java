package com.benudhar.securetransfer.transfer;

import com.benudhar.securetransfer.account.entity.Account;
import com.benudhar.securetransfer.account.dto.AccountStatus;
import com.benudhar.securetransfer.account.AccountRepository;
import com.benudhar.securetransfer.ledger.LedgerEntry;
import com.benudhar.securetransfer.ledger.LedgerEntryRepository;
import com.benudhar.securetransfer.transfer.dto.Transfer;
import com.benudhar.securetransfer.transfer.dto.TransferRequest;
import com.benudhar.securetransfer.transfer.dto.TransferResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

@Service
public class TransferService {
    private final AccountRepository accountRepository;
    private final TransferRepository transferRepository;
    private final LedgerEntryRepository ledgerRepository;

    public TransferService(AccountRepository accountRepository, TransferRepository transferRepository,
                           LedgerEntryRepository ledgerRepository) {
        this.accountRepository = accountRepository;
        this.transferRepository = transferRepository;
        this.ledgerRepository = ledgerRepository;
    }

    @Transactional
    public TransferResult transfer(String idempotencyKey, TransferRequest request) {
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw new IllegalArgumentException("Idempotency-Key header is required");
        }

        var existing = transferRepository.findByIdempotencyKey(idempotencyKey);
        if (existing.isPresent()) {
            Transfer previous = existing.get();
            validateSameRequest(previous, request);
            return TransferResult.replay(
                    TransferResponse.from(previous)
            );
        }

        if (Objects.equals(request.fromAccountId(), request.toAccountId())) {
            throw new IllegalArgumentException("Source and destination accounts must be different");
        }

        // Always acquire row locks in ascending ID order to reduce deadlock risk.
        Long firstId = Math.min(request.fromAccountId(), request.toAccountId());
        Long secondId = Math.max(request.fromAccountId(), request.toAccountId());

        Account first = accountRepository.findByIdForUpdate(firstId)
                .orElseThrow(() -> new IllegalArgumentException("Account not found: " + firstId));
        Account second = accountRepository.findByIdForUpdate(secondId)
                .orElseThrow(() -> new IllegalArgumentException("Account not found: " + secondId));

        Account source = first.getId().equals(request.fromAccountId()) ? first : second;
        Account destination = first.getId().equals(request.toAccountId()) ? first : second;

        if (source.getStatus() != AccountStatus.ACTIVE
                || destination.getStatus() != AccountStatus.ACTIVE) {
            throw new IllegalStateException("Both accounts must be ACTIVE");
        }

        if (!source.getCurrency().equalsIgnoreCase(request.currency())
                || !destination.getCurrency().equalsIgnoreCase(request.currency())) {
            throw new IllegalArgumentException("Account and transfer currencies must match");
        }

        BigDecimal amount = request.amount();
        source.debit(amount);
        destination.credit(amount);

        Transfer transfer = transferRepository.save(new Transfer(idempotencyKey, source.getId(),
                destination.getId(), amount, request.currency().toUpperCase(), request.description()));

        // Double-entry accounting: every transfer produces equal debit and credit entries.
        String currency = request.currency(); // already trimmed and uppercased in TransferRequest

        ledgerRepository.saveAll(List.of(
                LedgerEntry.debit(transfer.getId(), source.getId(), amount, currency),
                LedgerEntry.credit(transfer.getId(), destination.getId(), amount, currency)));
        return TransferResult.created(TransferResponse.from(transfer));
    }

    private void validateSameRequest(Transfer existing, TransferRequest request) {
        boolean same = existing.getFromAccountId().equals(request.fromAccountId())
                && existing.getToAccountId().equals(request.toAccountId())
                && existing.getAmount().compareTo(request.amount()) == 0
                && existing.getCurrency().equalsIgnoreCase(request.currency());
        if (!same) throw new IllegalStateException("Idempotency key was already used with a different request");
    }

    @Transactional(readOnly = true)
    public Optional<Transfer> findById(UUID id) {
        return transferRepository.findById(id);
    }
}
