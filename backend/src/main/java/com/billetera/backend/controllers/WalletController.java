package com.billetera.backend.controllers;

import com.billetera.backend.dtos.DepositRequest;
import com.billetera.backend.dtos.RecipientLookupResponse;
import com.billetera.backend.dtos.TransactionResponse;
import com.billetera.backend.dtos.TransferRequest;
import com.billetera.backend.dtos.WalletSummaryResponse;
import com.billetera.backend.security.AuthenticatedUser;
import com.billetera.backend.services.WalletService;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/wallets")
@RequiredArgsConstructor
public class WalletController {

    private final WalletService walletService;

    @GetMapping("/me")
    public ResponseEntity<WalletSummaryResponse> getMyWallet(@AuthenticationPrincipal AuthenticatedUser currentUser) {
        return ResponseEntity.ok(walletService.getMyWallet(currentUser.userId()));
    }

    @GetMapping("/lookup/{identifier}")
    public ResponseEntity<RecipientLookupResponse> lookupRecipient(
            @AuthenticationPrincipal AuthenticatedUser currentUser,
            @PathVariable String identifier
    ) {
        return ResponseEntity.ok(walletService.lookupRecipient(currentUser.userId(), identifier));
    }

    @GetMapping("/recent-contacts")
    public ResponseEntity<List<RecipientLookupResponse>> getRecentContacts(
            @AuthenticationPrincipal AuthenticatedUser currentUser
    ) {
        return ResponseEntity.ok(walletService.getRecentContacts(currentUser.userId()));
    }

    @PostMapping("/deposit")
    public ResponseEntity<TransactionResponse> deposit(
            @AuthenticationPrincipal AuthenticatedUser currentUser,
            @Valid @RequestBody DepositRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(walletService.deposit(currentUser.userId(), request));
    }

    @PostMapping("/transfer")
    public ResponseEntity<TransactionResponse> transfer(
            @AuthenticationPrincipal AuthenticatedUser currentUser,
            @Valid @RequestBody TransferRequest request
    ) {
        return ResponseEntity.ok(walletService.transfer(currentUser.userId(), request));
    }

    @GetMapping("/transactions")
    public ResponseEntity<List<TransactionResponse>> getTransactions(
            @AuthenticationPrincipal AuthenticatedUser currentUser,
            @RequestParam(name = "filter", defaultValue = "ALL") String filter
    ) {
        return ResponseEntity.ok(walletService.getTransactions(currentUser.userId(), filter));
    }
}
