package com.benudhar.securetransfer.refund;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface RefundRepository extends JpaRepository<Refund, UUID> {
    List<Refund> findByPaymentId(UUID paymentId);

    Optional<Refund> findByPaymentIdAndIdempotencyKey(UUID paymentId, String key);

}
