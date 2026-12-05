package com.benudhar.securetransfer.account;

import com.benudhar.securetransfer.account.dto.AccountResponse;
import com.benudhar.securetransfer.account.dto.CreateAccountRequest;
import com.benudhar.securetransfer.account.dto.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;

@RestController
@RequestMapping("/api/v1/accounts")
@Tag(name = "Accounts")
public class AccountController {

    private final AccountService accountService;

    public AccountController(AccountService accountService) {
        this.accountService = accountService;
    }

    @PostMapping
    @Operation(summary = "Open a new account")
    public ResponseEntity<AccountResponse> create(@Valid @RequestBody CreateAccountRequest request) {

        AccountResponse created = accountService.create(request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequestUri()
                .path("/{id}")
                .buildAndExpand(created.id())
                .toUri();

        return ResponseEntity.created(location).body(created);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get an account by id")
    public AccountResponse get(@PathVariable Long id) {
        return accountService.get(id);
    }

    @GetMapping
    @Operation(summary = "List accounts (paged)")
    public PageResponse<AccountResponse> list(@PageableDefault(size = 20, sort = "id") Pageable pageable) {
        return accountService.list(pageable);
    }
}