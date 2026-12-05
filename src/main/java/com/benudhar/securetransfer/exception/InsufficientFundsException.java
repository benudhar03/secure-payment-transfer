package com.benudhar.securetransfer.exception;

public class InsufficientFundsException extends DomainException {

    public InsufficientFundsException(Long accountId) {
        super(ErrorCode.INSUFFICIENT_FUNDS, "Insufficient funds in account " + accountId);
    }
}