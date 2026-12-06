package com.benudhar.securetransfer.payment.repo;

import com.benudhar.securetransfer.payment.entity.Payment;
import com.benudhar.securetransfer.payment.enums.PaymentStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public interface PaymentRepository extends JpaRepository<Payment, UUID> {

    Optional<Payment> findByIdempotencyKey(String idempotencyKey);
    long countByStatus(PaymentStatus status);
    Page<Payment> findByStatus(PaymentStatus status, Pageable pageable);
    Page<Payment> findByMerchantReference(String merchantReference, Pageable pageable);

    // Use when handling provider events, so two concurrent webhooks
    // for the same payment can't both update it at once.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Payment p where p.id = :id")
    Optional<Payment> findByIdForUpdate(@Param("id") UUID id);

    List<Payment> findByStatusInAndUpdatedAtBefore(Set<PaymentStatus> inFlight, Instant cutoff);
}