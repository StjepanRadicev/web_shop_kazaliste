package com.ecommerce.project.payload;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class UpdateUserBlockedRequest {

    @NotNull(message = "Status blokiranja je obavezan.")
    private Boolean blocked;
}