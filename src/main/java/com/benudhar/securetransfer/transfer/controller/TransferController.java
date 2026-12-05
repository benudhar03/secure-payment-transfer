package com.benudhar.securetransfer.transfer.controller;

import com.benudhar.securetransfer.transfer.dto.TransferRequest;
import com.benudhar.securetransfer.transfer.dto.TransferResponse;
import com.benudhar.securetransfer.transfer.dto.TransferResult;
import com.benudhar.securetransfer.transfer.service.TransferService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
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

import static com.benudhar.securetransfer.constants.ApplicationConstant.MAX_KEY_LENGTH;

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
    @Operation(summary = "Create a transfer (idempotent)",
            description = "Moves money between two accounts. Retrying with the same Idempotency-Key "
                    + "and body returns the original transfer with 200.")
    @ApiResponse(responseCode = "201", description = "Transfer created")
    @ApiResponse(responseCode = "200", description = "Replay of an earlier identical request")
    @ApiResponse(responseCode = "404", description = "Account not found")
    @ApiResponse(responseCode = "422", description = "Account not active, insufficient funds, or key reused with a different request")
    public ResponseEntity<TransferResponse> createTransfer(
            @RequestHeader("Idempotency-Key") @NotBlank @Size(max = MAX_KEY_LENGTH) String idempotencyKey,
            @Valid @RequestBody TransferRequest request) {

        TransferResult result = transferService.createTransfer(idempotencyKey, request);

        URI location = ServletUriComponentsBuilder.fromCurrentRequestUri()
                .path("/{id}")
                .buildAndExpand(result.response().transferId())
                .toUri();

        if (result.replayed()) {
            return ResponseEntity.ok().location(location).body(result.response());
        }
        return ResponseEntity.created(location).body(result.response());
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get transfer details")
    @ApiResponse(responseCode = "404", description = "Transfer not found")
    public TransferResponse getTransfer(@PathVariable UUID id) {
        return transferService.getTransfer(id);
    }
}