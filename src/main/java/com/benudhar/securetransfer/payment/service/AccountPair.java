package com.benudhar.securetransfer.payment.service;

import com.benudhar.securetransfer.account.entity.Account;

/** The two locked accounts of a transfer, in business order (not lock order). */
public record AccountPair(Account source, Account destination) {}