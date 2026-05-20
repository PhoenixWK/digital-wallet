package com.fintech.digital_wallet.dto.response;


import org.springframework.http.HttpStatus;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class TransactionResponse<T> {

    private HttpStatus status;

    private String message;

    private T data;
 
    /*@NotNull(message = "Transaction ID cannot be null")
    private Long id;


    private String sourceAccountId;

    private String targetAccountId;

    @NotNull(message = "Amount cannot be null")
    @Positive(message = "Amount must be positive and greater than zero")
    private BigDecimal amount;

    @NotNull(message = "Transaction type cannot be null")
    private TransactionType type;

    @NotNull(message = "Transaction status cannot be null")
    private TransactionStatus status;

    @Size(max = 255, message = "Description cannot exceed 255 characters")
    private String description;

    @PastOrPresent(message = "Created at must be in the past or present")
    private LocalDateTime createdAt;*/
}
