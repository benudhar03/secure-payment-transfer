package com.benudhar.securetransfer.exception;

public class DuplicateAccountNumberException extends DomainException {

        public DuplicateAccountNumberException(String accountNumber) {
            super(ErrorCode.ACCOUNT_NUMBER_EXISTS, "Account number already exists: " + accountNumber);
        }
    }