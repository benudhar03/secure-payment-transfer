
package com.benudhar.securetransfer.ledger;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public interface LedgerEntryRepository extends JpaRepository<LedgerEntry, Long> {

    // Fetch all ledger entries associated with a transfer.
    List<LedgerEntry> findByTransferId(UUID transferId);

    // Fetch account ledger history with pagination.
    Page<LedgerEntry> findByAccountIdOrderByCreatedAtDesc(Long accountId, Pageable pageable);

    // Calculate total debit or credit amount.
    @Query("""
        SELECT COALESCE(SUM(e.amount), 0)
        FROM LedgerEntry e
        WHERE e.entryType = :type
        """)
    BigDecimal sumByType(@Param("type") EntryType type);

    // Identify transfers with missing or unbalanced debit/credit entries.
    @Query(value = """
        SELECT COUNT(*)
        FROM (
            SELECT transfer_id
            FROM ledger_entries
            GROUP BY transfer_id
            HAVING COUNT(*) <> 2
                OR SUM(
                    CASE
                        WHEN entry_type = 'DEBIT' THEN amount
                        ELSE -amount
                    END
                ) <> 0
        ) t
        """, nativeQuery = true)
    int countUnbalancedTransfers();

    // Verify account balances against opening balances and ledger movements.
    @Query(value = """
        SELECT COUNT(*)
        FROM (
            SELECT a.id
            FROM account a
            LEFT JOIN (
                SELECT account_id,
                       SUM(
                           CASE
                               WHEN entry_type = 'CREDIT' THEN amount
                               ELSE -amount
                           END
                       ) AS net
                FROM ledger_entries
                GROUP BY account_id
            ) l ON l.account_id = a.id
            WHERE a.balance <> a.opening_balance + COALESCE(l.net, 0)
        ) m
        """, nativeQuery = true)
    int countAccountMismatches();
}
