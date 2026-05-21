package com.fintech.digital_wallet.service;

import com.fintech.digital_wallet.dto.TransactionDTO;
import com.fintech.digital_wallet.dto.request.CreateAccountRequest;
import com.fintech.digital_wallet.dto.request.DepositRequest;
import com.fintech.digital_wallet.dto.request.TransferRequest;
import com.fintech.digital_wallet.dto.request.WithdrawRequest;
import com.fintech.digital_wallet.dto.response.AccountResponse;
import com.fintech.digital_wallet.dto.response.TransactionResponse;

public interface WalletService {
    AccountResponse createAccount(CreateAccountRequest request);
    AccountResponse getAccountByAccountNumber(String accountNumber);
    TransactionResponse<TransactionDTO> deposit (DepositRequest request, String accountNumber);
    TransactionResponse<TransactionDTO> withdraw (WithdrawRequest request);
    TransactionResponse<TransactionDTO> transfer (String fromAccountNumber, TransferRequest request);   
}
