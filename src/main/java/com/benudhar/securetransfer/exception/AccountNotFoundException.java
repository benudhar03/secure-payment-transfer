package com.benudhar.securetransfer.exception;


import lombok.Getter;

@Getter
public class AccountNotFoundException extends DomainException {

    private final String accountNo;

    public AccountNotFoundException(String accountNo) {
        super(ErrorCode.ACCOUNT_NOT_FOUND, "Account not found: " + accountNo);
        this.accountNo = accountNo;
    }

}