package com.benudhar.securetransfer.account;

import com.benudhar.securetransfer.account.dto.AccountResponse;
import com.benudhar.securetransfer.account.dto.CreateAccountRequest;
import com.benudhar.securetransfer.account.dto.PageResponse;
import com.benudhar.securetransfer.account.entity.Account;
import com.benudhar.securetransfer.exception.AccountNotFoundException;
import com.benudhar.securetransfer.exception.DuplicateAccountNumberException;
import com.benudhar.securetransfer.exception.UnsupportedCurrencyException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Currency;

@Service
public class AccountService {

    private final AccountRepository accountRepository;

    public AccountService(AccountRepository accountRepository) {
        this.accountRepository = accountRepository;
    }

    public AccountResponse openAccount(CreateAccountRequest request) {
        validateCurrency(request.currency());

        if (accountRepository.existsByAccountNumber(request.accountNumber())) {
            throw new DuplicateAccountNumberException(request.accountNumber());
        }
        try {
            Account saved = accountRepository.saveAndFlush(new Account(
                    request.customerId(),
                    request.accountNumber(),
                    request.currency(),
                    request.openingBalance()));
            return AccountResponse.from(saved);
        } catch (DataIntegrityViolationException ex) {
            throw new DuplicateAccountNumberException(request.accountNumber());
        }
    }

    @Transactional(readOnly = true)
    public AccountResponse getAccountByNumber(String accountNo) {
        return accountRepository.findByAccountNumber(accountNo)
                .map(AccountResponse::from)
                .orElseThrow(() -> new AccountNotFoundException(accountNo));
    }

    @Transactional(readOnly = true)
    public PageResponse<AccountResponse> listAccounts(Pageable pageable) {
        return PageResponse.from(accountRepository.findAll(pageable), AccountResponse::from);
    }

    private void validateCurrency(String code) {
        try {
            Currency.getInstance(code);
        } catch (IllegalArgumentException e) {
            throw new UnsupportedCurrencyException(code);
        }
    }
}