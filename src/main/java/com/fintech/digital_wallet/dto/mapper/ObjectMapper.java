package com.fintech.digital_wallet.dto.mapper;

import com.fintech.digital_wallet.domain.entity.transaction.Transaction;
import com.fintech.digital_wallet.dto.TransactionDTO;

public class ObjectMapper {
    public static Transaction mapToTransactionEntity(TransactionDTO transactionDTO) {
        if (transactionDTO == null) {
            return null;
        }

        Transaction transaction = Transaction.builder()
            .sourceAccount(transactionDTO.getSourceAccount())
            .targetAccount(transactionDTO.getTargetAccount())
            .amount(transactionDTO.getAmount())
            .type(transactionDTO.getType())
            .status(transactionDTO.getStatus())
            .description(transactionDTO.getDescription())
            .createdAt(transactionDTO.getCreatedAt())
            .build();

        if(transactionDTO.getId() != null) {
            transaction.setId(transactionDTO.getId());
        }

        return transaction;
    }

    public static TransactionDTO mapToTransactionDTO(Transaction transaction) {
        if (transaction == null) {
            return null;
        }

        TransactionDTO transactionDTO = TransactionDTO.builder()
            .sourceAccount(transaction.getSourceAccount())
            .targetAccount(transaction.getTargetAccount())
            .amount(transaction.getAmount())
            .type(transaction.getType())
            .status(transaction.getStatus())
            .description(transaction.getDescription())
            .createdAt(transaction.getCreatedAt())
            .build();

        if(transaction.getId() != null) {
            transactionDTO.setId(transaction.getId());
        }

        return transactionDTO;
    }
}
