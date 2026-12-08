package com.benudhar.securetransfer.transfer.service;

import com.benudhar.securetransfer.account.AccountRepository;
import com.benudhar.securetransfer.account.dto.AccountStatus;
import com.benudhar.securetransfer.account.entity.Account;
import com.benudhar.securetransfer.exception.AccountNotActiveException;
import com.benudhar.securetransfer.exception.AccountNotFoundException;
import com.benudhar.securetransfer.exception.DomainException;
import com.benudhar.securetransfer.exception.IdempotencyConflictException;
import com.benudhar.securetransfer.exception.TransferNotFoundException;
import com.benudhar.securetransfer.ledger.LedgerEntry;
import com.benudhar.securetransfer.ledger.LedgerEntryRepository;
import com.benudhar.securetransfer.outbox.service.OutboxEnqueueService;
import com.benudhar.securetransfer.payment.dto.CreatePaymentRequest;
import com.benudhar.securetransfer.payment.dto.PaymentResponse;
import com.benudhar.securetransfer.payment.dto.RefundRequest;
import com.benudhar.securetransfer.payment.entity.Payment;
import com.benudhar.securetransfer.payment.enums.CaptureMode;
import com.benudhar.securetransfer.payment.repo.PaymentRepository;
import com.benudhar.securetransfer.payment.service.*;
import com.benudhar.securetransfer.transfer.dto.Transfer;
import com.benudhar.securetransfer.transfer.dto.TransferRequest;
import com.benudhar.securetransfer.transfer.dto.TransferResponse;
import com.benudhar.securetransfer.transfer.dto.TransferResult;
import com.benudhar.securetransfer.transfer.enums.TransferStatus;
import com.benudhar.securetransfer.transfer.repository.TransferRepository;
import com.benudhar.securetransfer.utils.ApplicationUtil;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Money transfers, in two modes.
 *
 * 1. Internal transfer (request.payment() == null)
 *    Everything is stored in a single database transaction, not in separate commits:
 *      1. Validate idempotency key and request
 *      2. Lock source and destination accounts
 *      3. Debit source and credit destination
 *      4. Save transfer record
 *      5. Save debit and credit ledger entries
 *      6. Mark transfer COMPLETED
 *      7. Save TRANSFER_COMPLETED event in outbox
 *    If any operation fails before the commit, the entire transaction rolls back,
 *    including the outbox record.
 *
 * 2. Payment-funded transfer (request.payment() != null)
 *    The customer is charged first, and money only moves once the payment is CAPTURED.
 *    No transaction or account lock is ever held while the payment provider is being called,
 *    so this flow is several short transactions instead of one:
 *      a. short tx: validate and record the transfer as PAYMENT_PENDING
 *      b. no tx:    run the payment (initiate, authorize, capture)
 *      c. short tx: link the payment to the transfer
 *      d. short tx: lock the accounts and perform steps 3 to 7 above, or fail the transfer
 *    If the payment is still pending, or the process dies in between, TransferPaymentSweeper
 *    calls progressPaymentPendingTransfer until the transfer completes or fails.
 *    If the accounts cannot take the transfer after the customer was charged, the transfer is
 *    marked FAILED and the payment is refunded.
 *
 * Because of mode 2, createTransfer is NOT annotated with @Transactional and must not be called
 * from inside another transaction. Mode 1 opens its own transaction through a TransactionTemplate.
 */
@Slf4j
@Service
public class TransferService {


    private final AccountRepository accountRepository;
    private final TransferRepository transferRepository;
    private final LedgerEntryRepository ledgerRepository;
    private final PaymentRepository paymentRepository;
    private final PaymentOrchestrator paymentOrchestrator;
    private final PaymentService paymentService;
    private final OutboxEnqueueService outboxEnqueueService;
    private final TransactionTemplate tx;

    public TransferService(AccountRepository accountRepository,
                           TransferRepository transferRepository,
                           LedgerEntryRepository ledgerRepository,
                           PaymentRepository paymentRepository,
                           PaymentOrchestrator paymentOrchestrator,
                           PaymentService paymentService,
                           OutboxEnqueueService outboxEnqueueService,
                           PlatformTransactionManager transactionManager) {
        this.accountRepository = accountRepository;
        this.transferRepository = transferRepository;
        this.ledgerRepository = ledgerRepository;
        this.paymentRepository = paymentRepository;
        this.paymentOrchestrator = paymentOrchestrator;
        this.paymentService = paymentService;
        this.outboxEnqueueService = outboxEnqueueService;
        this.tx = new TransactionTemplate(transactionManager);
    }


    public TransferResult createTransfer(String idempotencyKey, TransferRequest request) {
        String key = ApplicationUtil.normalizeKey(idempotencyKey);

        if (Objects.equals(request.fromAccountId(), request.toAccountId())) {
            throw new IllegalArgumentException("Source and destination accounts must be different");
        }
        BigDecimal amount = request.amount();
        if (amount == null || amount.signum() <= 0) {
            throw new IllegalArgumentException("Amount must be greater than zero");
        }
        String currency = request.currency().trim().toUpperCase(Locale.ROOT);
        if (request.payment() == null) {
            return tx.execute(status -> executeInternalTransfer(key, request, currency));
        }
        return createPaymentFundedTransfer(key, request, currency);
    }


    private TransferResult executeInternalTransfer(String key, TransferRequest request, String currency) {
        // Fast path: a retry of a transfer that already completed.
        Optional<Transfer> existing = transferRepository.findByIdempotencyKey(key);
        if (existing.isPresent()) {
            return replay(existing.get(), request);
        }

        AccountPair accounts = lockAccounts(request.fromAccountId(), request.toAccountId());

        // Race path: a concurrent request with the same key may have committed while we waited
        // for the locks (READ COMMITTED sees it on this re-check).
        existing = transferRepository.findByIdempotencyKey(key);
        if (existing.isPresent()) {
            return replay(existing.get(), request);
        }

        Transfer transfer = transferRepository.save(new Transfer(
                key, request.fromAccountId(), request.toAccountId(),
                request.amount(), currency, request.description()));

        applyMovement(transfer, accounts);

        return TransferResult.created(TransferResponse.from(transfer));
    }


    private TransferResult createPaymentFundedTransfer(String key, TransferRequest request, String currency) {
        PaymentTransferIntent intent;
        try {
            intent = tx.execute(status -> recordPaymentIntent(key, request, currency));
        } catch (DataIntegrityViolationException ex) {
            // A concurrent request with the same key inserted first: continue from its transfer.
            intent = tx.execute(status -> transferRepository.findByIdempotencyKey(key)
                    .map(existing -> {
                        checkSameRequest(existing, request);
                        return new PaymentTransferIntent(existing, true);
                    })
                    .orElseThrow(() -> ex));
        }

        Transfer transfer = intent.transfer();
        UUID transferId = transfer.getId();

        // Already settled, failed or abandoned: just report it.
        if (intent.existing() && transfer.getStatus() != TransferStatus.PAYMENT_PENDING) {
            return TransferResult.replay(TransferResponse.from(transfer));
        }

        // New transfer, or a retry of one whose payment was never started.
        if (transfer.getPaymentId() == null) {
            PaymentResponse payment = paymentOrchestrator.pay(
                    paymentKeyFor(transferId),
                    new CreatePaymentRequest(
                            "TRANSFER-" + transferId,
                            transfer.getAmount(),
                            transfer.getCurrency(),
                            request.payment().network(),
                            CaptureMode.AUTOMATIC));
            linkPayment(transferId, payment.paymentId());
        }

        TransferResponse response = progressPaymentPendingTransfer(transferId, false);
        return intent.existing() ? TransferResult.replay(response) : TransferResult.created(response);
    }

    /** Validates cheaply and records the transfer as PAYMENT_PENDING. No account lock, no provider call. */
    private PaymentTransferIntent recordPaymentIntent(String key, TransferRequest request, String currency) {
        Optional<Transfer> existing = transferRepository.findByIdempotencyKey(key);
        if (existing.isPresent()) {
            checkSameRequest(existing.get(), request);
            return new PaymentTransferIntent(existing.get(), true);
        }

        // Fail before charging anyone. The authoritative checks run again under lock at settlement.
        precheckAccount(request.fromAccountId(), currency);
        precheckAccount(request.toAccountId(), currency);

        Transfer transfer = transferRepository.saveAndFlush(Transfer.awaitingPayment(
                key, request.fromAccountId(), request.toAccountId(),
                request.amount(), currency, request.description()));
        return new PaymentTransferIntent(transfer, false);
    }

    private void precheckAccount(Long accountId, String currency) {
        Account account = accountRepository.findById(accountId)
                .orElseThrow(() -> new AccountNotFoundException(String.valueOf(accountId)));
        requireActive(account);
        if (!account.getCurrency().equalsIgnoreCase(currency)) {
            throw new IllegalArgumentException("Account and transfer currencies must match");
        }
    }

    private void linkPayment(UUID transferId, UUID paymentId) {
        tx.executeWithoutResult(status -> {
            Transfer transfer = lockTransfer(transferId);
            if (transfer.getStatus() == TransferStatus.PAYMENT_PENDING && transfer.getPaymentId() == null) {
                transfer.attachPayment(paymentId);
            }
        });
    }

    /**
     * Looks at the funding payment of a PAYMENT_PENDING transfer and acts on it:
     * CAPTURED moves the money, FAILED or REVERSED fails the transfer, anything else leaves it waiting.
     * Safe to call repeatedly and from several places.
     *
     * @param abandonIfNoPayment fail the transfer if no payment was ever created for it
     *                           (nothing was charged, so nothing needs refunding)
     */
    public TransferResponse progressPaymentPendingTransfer(UUID transferId, boolean abandonIfNoPayment) {
        try {
            return tx.execute(status -> settleInTransaction(transferId, abandonIfNoPayment));
        } catch (DomainException | IllegalArgumentException ex) {
            // The customer has been charged but the accounts cannot take the transfer
            // (frozen, closed, insufficient funds). Fail it and give the money back.
            log.warn("Settlement of transfer {} failed: {}", transferId, ex.getMessage());
            return failAndRefund(transferId);
        }
    }

    private TransferResponse settleInTransaction(UUID transferId, boolean abandonIfNoPayment) {
        Transfer transfer = lockTransfer(transferId);
        if (transfer.getStatus() != TransferStatus.PAYMENT_PENDING) {
            return TransferResponse.from(transfer); // already settled by another path
        }

        // Crash recovery: the payment may exist under its deterministic key without being linked yet.
        if (transfer.getPaymentId() == null) {
            Optional<Payment> found = paymentRepository.findByIdempotencyKey(paymentKeyFor(transferId));
            if (found.isPresent()) {
                transfer.attachPayment(found.get().getId());
            } else {
                if (abandonIfNoPayment) {
                    transfer.markFailed();
                }
                return TransferResponse.from(transfer);
            }
        }

        Payment payment = paymentRepository.findById(transfer.getPaymentId())
                .orElseThrow(() -> new IllegalStateException(
                        "Payment " + transfer.getPaymentId() + " of transfer " + transferId + " is missing"));

        switch (payment.getStatus()) {
            case CAPTURED -> {
                AccountPair accounts = lockAccounts(transfer.getFromAccountId(), transfer.getToAccountId());
                applyMovement(transfer, accounts);
            }
            case FAILED, REVERSED -> transfer.markFailed(); // the customer was not charged
            default -> { /* payment still in flight: keep waiting */ }
        }
        return TransferResponse.from(transfer);
    }

    /** Marks the transfer FAILED, then refunds the captured payment outside any transaction. */
    private TransferResponse failAndRefund(UUID transferId) {
        FailedSettlement failed = tx.execute(status -> {
            Transfer transfer = lockTransfer(transferId);
            if (transfer.getStatus() == TransferStatus.PAYMENT_PENDING) {
                transfer.markFailed();
                return new FailedSettlement(transfer.getPaymentId(), transfer.getAmount(), TransferResponse.from(transfer), true);
            }
            return new FailedSettlement(null, transfer.getAmount(), TransferResponse.from(transfer), false);
        });

        if (failed.changed() && failed.paymentId() != null) {
            try {
                paymentService.refundPayment(failed.paymentId(), "transfer-refund-" + transferId,
                        new RefundRequest(failed.amount()));
            } catch (RuntimeException ex) {
                log.error("Transfer {} failed after payment {} was captured and the automatic refund also failed; "
                        + "manual refund required", transferId, failed.paymentId(), ex);
            }
        }
        return failed.response();
    }

    @Transactional(readOnly = true)
    public TransferResponse getTransfer(UUID id) {
        return transferRepository.findById(id)
                .map(TransferResponse::from)
                .orElseThrow(() -> new TransferNotFoundException(id));
    }


    private AccountPair lockAccounts(Long fromId, Long toId) {
        // Always acquire row locks in ascending ID order to reduce deadlock risk.
        Long firstId = Math.min(fromId, toId);
        Long secondId = Math.max(fromId, toId);

        Account first = accountRepository.findByIdForUpdate(firstId)
                .orElseThrow(() -> new AccountNotFoundException(String.valueOf(firstId)));
        Account second = accountRepository.findByIdForUpdate(secondId)
                .orElseThrow(() -> new AccountNotFoundException(String.valueOf(secondId)));

        Account source = first.getId().equals(fromId) ? first : second;
        Account destination = first.getId().equals(toId) ? first : second;
        return new AccountPair(source, destination);
    }

    private void applyMovement(Transfer transfer, AccountPair accounts) {
        Account source = accounts.source();
        Account destination = accounts.destination();
        String currency = transfer.getCurrency();
        BigDecimal amount = transfer.getAmount();

        requireActive(source);
        requireActive(destination);

        if (!source.getCurrency().equalsIgnoreCase(currency)
                || !destination.getCurrency().equalsIgnoreCase(currency)) {
            throw new IllegalArgumentException("Account and transfer currencies must match");
        }

        source.debit(amount);
        destination.credit(amount);

        // Double-entry accounting: every transfer produces equal debit and credit entries.
        ledgerRepository.saveAll(List.of(
                LedgerEntry.debit(transfer.getId(), source.getId(), amount, currency),
                LedgerEntry.credit(transfer.getId(), destination.getId(), amount, currency)));

        transfer.markCompleted();
        outboxEnqueueService.enqueueTransferCompleted(transfer);
    }


    private TransferResult replay(Transfer existing, TransferRequest request) {
        checkSameRequest(existing, request);
        return TransferResult.replay(TransferResponse.from(existing));
    }

    private void checkSameRequest(Transfer existing, TransferRequest request) {
        boolean same = existing.getFromAccountId().equals(request.fromAccountId())
                && existing.getToAccountId().equals(request.toAccountId())
                && existing.getAmount().compareTo(request.amount()) == 0
                && existing.getCurrency().equalsIgnoreCase(request.currency());

        // A key first used for a payment-funded transfer cannot be replayed as an internal one, or the reverse.
        boolean funded = existing.getPaymentId() != null || existing.getStatus() == TransferStatus.PAYMENT_PENDING;
        boolean abandoned = existing.getStatus() == TransferStatus.FAILED && existing.getPaymentId() == null;
        boolean sameFunding = abandoned || (request.payment() != null) == funded;

        if (!same || !sameFunding) {
            throw new IdempotencyConflictException(
                    "Idempotency key was already used with a different transfer request");
        }
    }

    private void requireActive(Account account) {
        if (account.getStatus() != AccountStatus.ACTIVE) {
            throw new AccountNotActiveException(account.getId(), account.getStatus());
        }
    }

    private Transfer lockTransfer(UUID transferId) {
        return transferRepository.findByIdForUpdate(transferId)
                .orElseThrow(() -> new TransferNotFoundException(transferId));
    }

    /** Deterministic, so a retry or crash recovery always finds the same payment instead of charging twice. */
    private static String paymentKeyFor(UUID transferId) {
        return "transfer-" + transferId;
    }
}