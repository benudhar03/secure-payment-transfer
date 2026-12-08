package com.benudhar.securetransfer.payment.service;

import com.benudhar.securetransfer.transfer.dto.TransferResponse;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Outcome of failing a transfer whose payment was already captured.
 *
 * @param paymentId the payment to refund, or null if there is nothing to refund
 * @param changed   true only if this call moved the transfer to FAILED (so the refund is ours to issue)
 */
public record FailedSettlement(UUID paymentId, BigDecimal amount, TransferResponse response, boolean changed) {}