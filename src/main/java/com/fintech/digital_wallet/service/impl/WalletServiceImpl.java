package com.fintech.digital_wallet.service.impl;


import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import com.fintech.digital_wallet.domain.entity.account.Account;
import com.fintech.digital_wallet.domain.entity.transaction.Transaction;

import com.fintech.digital_wallet.domain.enums.TransactionStatus;
import com.fintech.digital_wallet.domain.enums.TransactionType;
import com.fintech.digital_wallet.dto.TransactionDTO;
import com.fintech.digital_wallet.dto.mapper.ObjectMapper;
import com.fintech.digital_wallet.dto.request.CreateAccountRequest;
import com.fintech.digital_wallet.dto.request.DepositRequest;
import com.fintech.digital_wallet.dto.request.TransferRequest;
import com.fintech.digital_wallet.dto.request.WithdrawRequest;
import com.fintech.digital_wallet.dto.response.AccountResponse;
import com.fintech.digital_wallet.dto.response.TransactionResponse;
import com.fintech.digital_wallet.exception.AppException;
import com.fintech.digital_wallet.repository.AccountRepository;
import com.fintech.digital_wallet.repository.TransactionRepository;
import com.fintech.digital_wallet.service.WalletService;

import jakarta.transaction.Transactional;

@Service
public class WalletServiceImpl implements WalletService {
    
    private final AccountRepository accountRepository;

    private final TransactionRepository transactionRepository;

    public WalletServiceImpl(AccountRepository accountRepository, TransactionRepository transactionRepository) {
        this.accountRepository = accountRepository;
        this.transactionRepository = transactionRepository;
    }

    @Override
    @Transactional
    public AccountResponse createAccount(CreateAccountRequest request) {
        Account account = Account.builder()
            .ownerName(request.getOwnerName())
            .build();

        account = accountRepository.save(account);

        return AccountResponse.builder()
            .id(account.getId())
            .accountNumber(account.getAccountNumber())
            .ownerName(account.getOwnerName())
            .balance(account.getBalance())
            .createdAt(account.getCreatedAt())
            .build();
    }

    @Override
    public AccountResponse getAccountByAccountNumber(String accountNumber) {
        Account account = accountRepository.findByAccountNumber(accountNumber)
            .orElseThrow(() -> new AppException(String.format("Tai khoan %s khong ton tai", accountNumber), HttpStatus.NOT_FOUND));
        return AccountResponse.builder()
            .id(account.getId())
            .accountNumber(account.getAccountNumber())
            .ownerName(account.getOwnerName())
            .balance(account.getBalance())
            .createdAt(account.getCreatedAt())
            .build();
    }

    @Override
    @Transactional
    public TransactionResponse<TransactionDTO> deposit(DepositRequest request, String accountNumber) {

        // Validate the deposit amount
        if(request.getAmount().compareTo(BigDecimal.valueOf(1000)) < 0) 
            throw new AppException("So tien toi thieu la 1,000d", HttpStatus.BAD_REQUEST);
        

        //Check if the account exists
        Account account = accountRepository.findByAccountNumber(accountNumber)
            .orElseThrow(() -> new AppException("Cannot find the account", HttpStatus.NOT_FOUND));

        // B3: Update balance, B4: Save account
        account.setBalance(account.getBalance().add(request.getAmount()));
        account = accountRepository.save(account);

        // B5: Save transaction AFTER account is updated (both are atomic under @Transactional)
        Transaction newTransaction = Transaction.builder()
            .sourceAccount(null)
            .targetAccount(account)
            .amount(request.getAmount())
            .type(TransactionType.DEPOSIT)
            .status(TransactionStatus.SUCCESS)
            .description(request.getDescription())
            .createdAt(LocalDateTime.now())
            .build();

        transactionRepository.save(newTransaction);

        return TransactionResponse.<TransactionDTO>builder()
            .status(HttpStatus.OK)
            .message("Deposit successful")
            .data(ObjectMapper.mapToTransactionDTO(newTransaction))
            .build();
            
    }

    @Override
    @Transactional
    public TransactionResponse<TransactionDTO> withdraw(WithdrawRequest request) {

        if(request.getAmount().compareTo(BigDecimal.valueOf(1000)) < 0)
            throw new AppException("So tien toi thieu la 1,000d", HttpStatus.BAD_REQUEST);

        Account account = accountRepository.findByAccountNumberWithLock(request.getAccountNumber())
            .orElseThrow(() -> new AppException("Cannot find the account", HttpStatus.NOT_FOUND));  

        if(request.getAmount().compareTo(account.getBalance()) > 0)
            throw new AppException("So tien khong du de rut", HttpStatus.BAD_REQUEST);

        account.setBalance(account.getBalance().subtract(request.getAmount()));
        account = accountRepository.save(account);

        TransactionDTO newTransactionDTO = TransactionDTO.builder()
            .sourceAccount(account)
            .targetAccount(null)
            .amount(request.getAmount())
            .type(TransactionType.WITHDRAWAL)
            .status(TransactionStatus.SUCCESS)
            .description(null)
            .createdAt(LocalDateTime.now())
            .build();


        Transaction newTransaction = ObjectMapper.mapToTransactionEntity(newTransactionDTO);
        transactionRepository.save(newTransaction);

        return TransactionResponse.<TransactionDTO>builder() 
            .status(HttpStatus.OK)
            .message("Withdraw successful")
            .data(ObjectMapper.mapToTransactionDTO(newTransaction))
            .build();
    }

    @Override
    @Transactional
    public TransactionResponse<TransactionDTO> transfer(String fromAccountNumber, TransferRequest request) {

        if(request.getAmount().compareTo(BigDecimal.valueOf(1000)) < 0) 
            throw new AppException("So tien toi thieu la 1,000d", HttpStatus.BAD_REQUEST);

        if(fromAccountNumber.equals(request.getTargetAccountNumber()))
            throw new AppException("Khong the chuyen tien cho chinh minh", HttpStatus.BAD_REQUEST);

        String firstAccountNumberForLock = fromAccountNumber.compareTo(request.getTargetAccountNumber()) < 0 ?
            fromAccountNumber : request.getTargetAccountNumber();

        String secondAccountNumberForLock = fromAccountNumber.compareTo(request.getTargetAccountNumber()) < 0 ?
            request.getTargetAccountNumber() : fromAccountNumber;
        
        Account firstAccountNumber = accountRepository.findByAccountNumberWithLock(firstAccountNumberForLock)
            .orElseThrow(() -> new AppException("tai khoan nguon khong ton tai", HttpStatus.NOT_FOUND));

        Account secondAccountNumber = accountRepository.findByAccountNumberWithLock(secondAccountNumberForLock)
            .orElseThrow(() -> new AppException("tai khoan dich khong ton tai", HttpStatus.NOT_FOUND));

        Account firstAccountWithLock = firstAccountNumber.getAccountNumber().equals(fromAccountNumber) ? firstAccountNumber : secondAccountNumber;
        Account secondAccountWithLock = firstAccountNumber.getAccountNumber().equals(fromAccountNumber) ? secondAccountNumber : firstAccountNumber;

        if(firstAccountWithLock.getBalance().compareTo(request.getAmount()) < 0)
            throw new AppException("so du khong du de chuyen khoan", HttpStatus.BAD_REQUEST);

        firstAccountWithLock.setBalance(firstAccountWithLock.getBalance().subtract(request.getAmount()));
        secondAccountWithLock.setBalance(secondAccountWithLock.getBalance().add(request.getAmount()));
        firstAccountWithLock = accountRepository.save(firstAccountWithLock);
        secondAccountWithLock = accountRepository.save(secondAccountWithLock);

        TransactionDTO newTransactionDTO = TransactionDTO.builder()
            .sourceAccount(firstAccountWithLock)
            .targetAccount(secondAccountWithLock)
            .amount(request.getAmount())
            .type(TransactionType.TRANSFER)
            .status(TransactionStatus.SUCCESS)
            .description(request.getDescription())
            .createdAt(LocalDateTime.now())
            .build();
        
        Transaction newTransaction = ObjectMapper.mapToTransactionEntity(newTransactionDTO);

        newTransaction = transactionRepository.save(newTransaction);


       return TransactionResponse.<TransactionDTO>builder()
            .status(HttpStatus.OK)
            .message("Giao dich chuyen tien thanh cong")
            .data(ObjectMapper.mapToTransactionDTO(newTransaction))
            .build();
    }

    @Override
    public TransactionResponse<Map<String, Object>> getAllTransactionsByAccountNumber (String accountNumber, int page, int size) {

        Account account = accountRepository.findByAccountNumber(accountNumber)
            .orElseThrow(() -> new AppException("Cannot find the account", HttpStatus.NOT_FOUND));

        Pageable pageable = PageRequest.of(page, size, Sort.by("createdAt").descending());

        Page<Transaction> transactionsPage = transactionRepository.findByAccountNumber(account.getAccountNumber(), pageable);

        HashMap<String, Object> response = new HashMap<>();
        response.put("totalElements", transactionsPage.getTotalElements());
        response.put("transactions", transactionsPage.getContent().stream().map(ObjectMapper::mapToTransactionDTO).toList());
        response.put("totalPages", transactionsPage.getTotalPages());
        response.put("currentPage", transactionsPage.getNumber());

        return TransactionResponse.<Map<String, Object>>builder()
            .status(HttpStatus.OK)
            .message("Transactions retrieved successfully")
            .data(response)
            .build();
    }
}
