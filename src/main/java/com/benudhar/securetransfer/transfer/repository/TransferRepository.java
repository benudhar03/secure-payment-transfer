package com.benudhar.securetransfer.transfer.repository;

import com.benudhar.securetransfer.transfer.dto.Transfer;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.Optional;
import java.util.UUID;

public interface TransferRepository extends JpaRepository<Transfer, UUID> {

    Optional<Transfer> findByIdempotencyKey(String idempotencyKey);

    @Query(value = """
    select count(*)
    from transfer t
    where t.status = 'COMPLETED'
      and not exists (
          select 1
          from ledger_entries l
          where l.transfer_id = t.id
      )
    """, nativeQuery = true)
    int countCompletedTransfersWithoutLedgerEntries();
}
