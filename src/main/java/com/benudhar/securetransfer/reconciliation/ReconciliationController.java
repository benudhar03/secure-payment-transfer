package com.benudhar.securetransfer.reconciliation;

import com.benudhar.securetransfer.reconciliation.response.ReconciliationResponse;
import org.springframework.web.bind.annotation.*;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;

/**
 * We verify that the money recorded as debited, credited, and reflected in account balances actually matches.
 * **/

@RestController
@RequestMapping("/api/v1/reconciliation")
@Tag(name = "Reconciliation")
//@PreAuthorize("hasRole('ADMIN')")
public class ReconciliationController {

    private final ReconciliationService service;

    public ReconciliationController(ReconciliationService service) {
        this.service = service;
    }

    @PostMapping("/run")
    @Operation(summary = "Run a ledger reconciliation and record the result")
    public ResponseEntity<ReconciliationResponse> run() {
        ReconciliationResponse response = service.runSummary();
        return ResponseEntity.status(201).body(response);
    }

    @GetMapping("/latest")
    @Operation(summary = "Get the most recent reconciliation result")
    public ReconciliationResponse latest() {
        return service.latest();
    }
}
