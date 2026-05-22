package com.fintech.digital_wallet.dto.request;

import java.math.BigDecimal;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Builder
@NoArgsConstructor
@AllArgsConstructor
@Getter
public class TransferRequest {
    @NotNull(message = "so tai khoan dich khong duoc de null")
    @NotBlank(message = "so tai khoan dich khong duoc de trong")
    private String targetAccountNumber;
    
    private String description;

    @NotNull(message = "so tien khong duoc de trong")
    @DecimalMin(value = "1000", message = "so tien chuyen khoan it nhat la 1000")
    private BigDecimal amount;
}
