package com.benudhar.securetransfer.transfer.service;

import com.benudhar.securetransfer.account.AccountRepository;
import com.benudhar.securetransfer.account.dto.AccountStatus;
import com.benudhar.securetransfer.account.entity.Account;
import com.benudhar.securetransfer.exception.AccountNotActiveException;
import com.benudhar.securetransfer.exception.AccountNotFoundException;
import com.benudhar.securetransfer.exception.IdempotencyConflictException;
import com.benudhar.securetransfer.exception.TransferNotFoundException;
import com.benudhar.securetransfer.ledger.LedgerEntry;
import com.benudhar.securetransfer.ledger.LedgerEntryRepository;
import com.benudhar.securetransfer.outbox.service.OutboxEnqueueService;
import com.benudhar.securetransfer.transfer.dto.Transfer;
import com.benudhar.securetransfer.transfer.dto.TransferRequest;
import com.benudhar.securetransfer.transfer.dto.TransferResponse;
import com.benudhar.securetransfer.transfer.dto.TransferResult;
import com.benudhar.securetransfer.transfer.repository.TransferRepository;
import com.benudhar.securetransfer.utils.ApplicationUtil;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * We are storing everything in a single database transaction, not in separate commits.
 * The key is that TransferService.createTransfer() is annotated with @Transactional.
 *
 * TransferService.createTransfer()
 * 1. Validate idempotency key and request
 * 2. Lock source and destination accounts
 * 3. Debit source and credit destination
 * 4. Save transfer record
 * 5. Save debit and credit ledger entries
 * 6. Mark transfer COMPLETED
 * 7. Save TRANSFER_COMPLETED event in outbox

 * If any operation fails before the commit, the entire transaction rolls back, including the outbox record.
 * **/
@Service
public class TransferService {

    private final AccountRepository accountRepository;
    private final TransferRepository transferRepository;
    private final LedgerEntryRepository ledgerRepository;
    private final OutboxEnqueueService outboxEnqueueService;

    public TransferService(AccountRepository accountRepository,
                           TransferRepository transferRepository,
                           LedgerEntryRepository ledgerRepository,
                           OutboxEnqueueService outboxEnqueueService) {
        this.accountRepository = accountRepository;
        this.transferRepository = transferRepository;
        this.ledgerRepository = ledgerRepository;
        this.outboxEnqueueService = outboxEnqueueService;
    }

    @Transactional
    public TransferResult createTransfer(String idempotencyKey, TransferRequest request) {
        String key = ApplicationUtil.normalizeKey(idempotencyKey);

        // Fast path: a retry of a transfer that already completed.
        Optional<Transfer> existing = transferRepository.findByIdempotencyKey(key);
        if (existing.isPresent()) {
            return replay(existing.get(), request);
        }

        if (Objects.equals(request.fromAccountId(), request.toAccountId())) {
            throw new IllegalArgumentException("Source and destination accounts must be different");
        }

        BigDecimal amount = request.amount();
        if (amount == null || amount.signum() <= 0) {
            throw new IllegalArgumentException("Amount must be greater than zero");
        }

        String currency = request.currency().trim().toUpperCase(Locale.ROOT);

        // Always acquire row locks in ascending ID order to reduce deadlock risk.
        Long firstId = Math.min(request.fromAccountId(), request.toAccountId());
        Long secondId = Math.max(request.fromAccountId(), request.toAccountId());

        Account first =
                accountRepository.findByIdForUpdate(firstId)
                        .orElseThrow(() -> new AccountNotFoundException(String.valueOf(firstId)));
        Account second =
                accountRepository.findByIdForUpdate(secondId)
                        .orElseThrow(() -> new AccountNotFoundException(String.valueOf(secondId)));

        // Race path: a concurrent request with the same key may have committed
        // while we waited for the locks (READ COMMITTED sees it on this re-check).
        existing = transferRepository.findByIdempotencyKey(key);
        if (existing.isPresent()) {
            return replay(existing.get(), request);
        }

        Account source = first.getId().equals(request.fromAccountId()) ? first : second;
        Account destination = first.getId().equals(request.toAccountId()) ? first : second;

        requireActive(source);
        requireActive(destination);

        if (!source.getCurrency().equalsIgnoreCase(currency)
                || !destination.getCurrency().equalsIgnoreCase(currency)) {
            throw new IllegalArgumentException("Account and transfer currencies must match");
        }

        source.debit(amount);
        destination.credit(amount);

        Transfer transfer = transferRepository.save(new Transfer(
                key, source.getId(), destination.getId(), amount, currency, request.description()));

        ledgerRepository.saveAll(List.of(
                LedgerEntry.debit(transfer.getId(), source.getId(), amount, currency),
                LedgerEntry.credit(transfer.getId(), destination.getId(), amount, currency)));

        transfer.markCompleted();
        outboxEnqueueService.enqueueTransferCompleted(transfer);

        return TransferResult.created(TransferResponse.from(transfer));
    }

    @Transactional(readOnly = true)
    public TransferResponse getTransfer(UUID id) {
        return transferRepository.findById(id)
                .map(TransferResponse::from)
                .orElseThrow(() -> new TransferNotFoundException(id));
    }

    private TransferResult replay(Transfer previous, TransferRequest request) {
        validateSameRequest(previous, request);
        return TransferResult.replay(TransferResponse.from(previous));
    }

    private void validateSameRequest(Transfer existing, TransferRequest request) {
        boolean same = existing.getFromAccountId().equals(request.fromAccountId())
                && existing.getToAccountId().equals(request.toAccountId())
                && existing.getAmount().compareTo(request.amount()) == 0
                && existing.getCurrency().equalsIgnoreCase(request.currency());
        if (!same) {
            throw new IdempotencyConflictException(
                    "Idempotency key was already used with a different transfer request");
        }
    }

    private void requireActive(Account account) {
        if (account.getStatus() != AccountStatus.ACTIVE) {
            throw new AccountNotActiveException(account.getId(), account.getStatus());
        }
    }
}