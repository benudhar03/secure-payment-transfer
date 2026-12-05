package com.benudhar.securetransfer.account;

import com.benudhar.securetransfer.account.dto.AccountResponse;
import com.benudhar.securetransfer.account.dto.CreateAccountRequest;
import com.benudhar.securetransfer.account.dto.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;

@RestController
@RequestMapping("/api/v1/account")
@Tag(name = "Accounts")
public class AccountController {

    private final AccountService accountService;

    public AccountController(AccountService accountService) {
        this.accountService = accountService;
    }

    @PostMapping
    @Operation(summary = "Open a new account")
    public ResponseEntity<AccountResponse> openAccount(@Valid @RequestBody CreateAccountRequest request) {

        AccountResponse created = accountService.openAccount(request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequestUri()
                .path("/{id}")
                .buildAndExpand(created.id())
                .toUri();

        return ResponseEntity.created(location).body(created);
    }

    @GetMapping("/number/{accountNo}")
    @Operation(summary = "Get an account by account number")
    public AccountResponse getAccountByNumber(@PathVariable String accountNo) {
        return accountService.getAccountByNumber(accountNo);
    }

    @GetMapping
    @Operation(summary = "List accounts (paged)")
    public PageResponse<AccountResponse> listAccounts(
            @ParameterObject @PageableDefault(size = 20, sort = "id") Pageable pageable) {
        return accountService.listAccounts(pageable);
    }
}