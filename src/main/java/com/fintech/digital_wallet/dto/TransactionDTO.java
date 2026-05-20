package com.fintech.digital_wallet.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import com.fintech.digital_wallet.domain.entity.account.Account;
import com.fintech.digital_wallet.domain.enums.TransactionStatus;
import com.fintech.digital_wallet.domain.enums.TransactionType;

import jakarta.persistence.Column;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class TransactionDTO {
    
    @Positive(message = "Transaction ID must be positive and greater than zero")
    private Long id;
   
    private Account sourceAccount;

    private Account targetAccount;

    @Positive(message = "Amount must be positive and greater than zero")
    @NotNull(message = "Amount cannot be null")
    private BigDecimal amount;

    @NotNull(message = "Transaction type cannot be null")
    private TransactionType type;

    @NotNull(message = "Transaction status cannot be null")
    private TransactionStatus status;

    @Size(max = 255, message = "Description cannot exceed 255 characters")
    private String description;

    @PastOrPresent(message = "Created at must be in the past or present")
    private LocalDateTime createdAt;


}
