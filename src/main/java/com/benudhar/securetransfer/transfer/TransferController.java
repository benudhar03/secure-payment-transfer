
package com.benudhar.securetransfer.transfer;

import com.benudhar.securetransfer.exception.TransferNotFoundException;
import com.benudhar.securetransfer.transfer.dto.TransferRequest;
import com.benudhar.securetransfer.transfer.dto.TransferResponse;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/transfers")
@Validated
@Tag(name = "Transfers", description = "Money transfer APIs")
public class TransferController {

    private final TransferService transferService;

    public TransferController(TransferService transferService) {
        this.transferService = transferService;
    }

    @PostMapping
    @Operation(
            summary = "Create a transfer",
            description = "Creates a money transfer with idempotency protection"
    )
    public ResponseEntity<TransferResponse> transfer(
            @RequestHeader("Idempotency-Key") @NotBlank @Size(max = 128) String idempotencyKey,
            @Valid @RequestBody TransferRequest request) {

        TransferResult result =
                transferService.transfer(idempotencyKey, request);
        URI location = ServletUriComponentsBuilder
                .fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(result.response().transferId())
                .toUri();
        if (result.replayed()) {
            return ResponseEntity.ok()
                    .location(location)
                    .body(result.response());
        }
        return ResponseEntity.created(location)
                .body(result.response());
    }

    @GetMapping("/{id}")
    @Operation(
            summary = "Get transfer details",
            description = "Retrieves transfer details using transfer ID"
    )
    public ResponseEntity<TransferResponse> getTransfer(@PathVariable UUID id) {

        TransferResponse response = transferService.findById(id)
                .map(TransferResponse::from)
                .orElseThrow(() -> new TransferNotFoundException(id));
        return ResponseEntity.ok(response);
    }
}
