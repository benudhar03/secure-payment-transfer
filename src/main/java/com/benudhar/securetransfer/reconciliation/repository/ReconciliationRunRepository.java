package com.benudhar.securetransfer.reconciliation.repository;

import com.benudhar.securetransfer.reconciliation.entity.ReconciliationRun;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface ReconciliationRunRepository extends JpaRepository<ReconciliationRun, Long> {

    Optional<ReconciliationRun> findFirstByOrderByRanAtDesc();
}
