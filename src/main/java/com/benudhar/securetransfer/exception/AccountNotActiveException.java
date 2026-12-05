package com.benudhar.securetransfer.exception;

import com.benudhar.securetransfer.account.dto.AccountStatus;

public class AccountNotActiveException extends DomainException {
    public AccountNotActiveException(Long id, AccountStatus status) {
        super(ErrorCode.ACCOUNT_NOT_ACTIVE, "Account " + id + " is " + status);
    }
}