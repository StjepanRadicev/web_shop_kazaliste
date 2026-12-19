package com.ecommerce.project.payload;

import com.ecommerce.project.model.AppRole;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class UpdateUserRoleRequest {

    @NotNull(message = "Korisnička uloga je obavezna.")
    private AppRole role;
}