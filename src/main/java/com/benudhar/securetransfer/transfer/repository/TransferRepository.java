package com.benudhar.securetransfer.transfer.repository;

import com.benudhar.securetransfer.transfer.dto.Transfer;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.Optional;
import java.util.UUID;

public interface TransferRepository extends JpaRepository<Transfer, UUID> {

    Optional<Transfer> findByIdempotencyKey(String idempotencyKey);

    @Query(value = """
    SELECT COUNT(*)
    FROM transfers t
    WHERE t.status = 'COMPLETED'
      AND NOT EXISTS (
          SELECT 1
          FROM ledger_entries l
          WHERE l.transfer_id = t.id
      )
    """, nativeQuery = true)
    int countCompletedTransfersWithoutLedgerEntries();
}
