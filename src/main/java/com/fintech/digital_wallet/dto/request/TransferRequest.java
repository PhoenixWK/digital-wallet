package com.fintech.digital_wallet.dto.request;

import java.math.BigDecimal;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Builder
@NoArgsConstructor
@AllArgsConstructor
@Getter
public class TransferRequest {
    private String targetAccountNumber;
    private String description;
    private BigDecimal amount;
}
