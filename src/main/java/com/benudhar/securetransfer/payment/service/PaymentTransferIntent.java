package com.benudhar.securetransfer.payment.service;

import com.benudhar.securetransfer.transfer.dto.Transfer;

/**
 * Result of the first short transaction of a payment-funded transfer.
 *
 * @param existing true when the transfer already existed (a retry), false when it was just created
 */
public record PaymentTransferIntent(Transfer transfer, boolean existing) {}