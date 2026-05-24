package com.fintech.digital_wallet.controller;

import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.fintech.digital_wallet.dto.TransactionDTO;
import com.fintech.digital_wallet.dto.request.CreateAccountRequest;
import com.fintech.digital_wallet.dto.request.DepositRequest;
import com.fintech.digital_wallet.dto.request.TransferRequest;
import com.fintech.digital_wallet.dto.request.WithdrawRequest;
import com.fintech.digital_wallet.dto.response.AccountResponse;
import com.fintech.digital_wallet.dto.response.TransactionResponse;
import com.fintech.digital_wallet.service.WalletService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1/wallets")
public class WalletController {
    private final WalletService walletService;

    public WalletController(WalletService walletService) {
        this.walletService = walletService;
    }

    @PostMapping
    public ResponseEntity<AccountResponse> createAccount (
        @Valid @RequestBody CreateAccountRequest request
    ) {
        AccountResponse response = walletService.createAccount(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping("/{accountNumber}")
    public ResponseEntity<AccountResponse> getAccount(@PathVariable String accountNumber) {
        AccountResponse response = walletService.getAccountByAccountNumber(accountNumber);
        return ResponseEntity.ok(response);
    }

    @PostMapping("/{accountNumber}/deposit")
    public ResponseEntity<?> deposit (@PathVariable String accountNumber, @RequestBody DepositRequest request) {
        return ResponseEntity.ok(walletService.deposit(request, accountNumber));
    }
    
    @PostMapping("/withdraw")
    public ResponseEntity<TransactionResponse<TransactionDTO>> withdraw (@RequestBody WithdrawRequest request) {
        return ResponseEntity.ok(walletService.withdraw(request));

    }

    @PostMapping("/{accountNumber}/transfer")
    public ResponseEntity<TransactionResponse<TransactionDTO>> transfer (@PathVariable String accountNumber, @Valid @RequestBody TransferRequest request) {
        return ResponseEntity.ok(walletService.transfer(accountNumber, request));
    }

    @GetMapping("/{accountNumber}/transactions")
    public ResponseEntity<?> getTransactionsByAccountNumber (
        @PathVariable String accountNumber,
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "10") int size
    ) {

        if (page < 0 || size < 1 || size > 100) {
            return ResponseEntity.badRequest().body(TransactionResponse.builder()
                .status(HttpStatus.BAD_REQUEST)
                .message("Invalid page or size parameters. Page must be non-negative and size must be between 1 and 100.")
                .build());
        }

        TransactionResponse<Map<String, Object>> response = walletService.getAllTransactionsByAccountNumber(accountNumber, page, size);
        return ResponseEntity.ok(response);
    }
}
