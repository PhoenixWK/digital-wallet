package com.fintech.digital_wallet.dto.response;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class AccountResponse {
    private Long id;
    private String ownerName;
    private String accountNumber;
    private BigDecimal balance;
    private LocalDateTime createdAt;
}
