package com.benudhar.securetransfer.exception;


public class AccountNotFoundException extends DomainException {

    private final Long accountId;

    public AccountNotFoundException(Long accountId) {
        super(ErrorCode.ACCOUNT_NOT_FOUND, "Account not found: " + accountId);
        this.accountId = accountId;
    }

    public Long getAccountId() {
        return accountId;
    }
}