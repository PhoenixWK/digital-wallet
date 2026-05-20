package com.fintech.digital_wallet.dto.request;

import java.math.BigDecimal;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Builder
@AllArgsConstructor
@NoArgsConstructor
@Getter
public class WithdrawRequest {
    @NotNull(message = "Account number cannot be null")
    private String accountNumber;

    @NotNull(message = "Amount cannot be null")
    @Positive(message = "Amount must be positive and greater than zero")
    private BigDecimal amount;
}
