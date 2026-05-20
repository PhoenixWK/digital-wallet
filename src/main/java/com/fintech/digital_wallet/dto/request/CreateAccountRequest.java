package com.fintech.digital_wallet.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class CreateAccountRequest {

    @NotBlank (message = "Owner name cannot be blank")
    @NotNull (message = "Owner name cannot be null")
    @Size (min = 2, max = 100, message = "Owner name must be between 2 and 100 characters")
    private String ownerName;
}
