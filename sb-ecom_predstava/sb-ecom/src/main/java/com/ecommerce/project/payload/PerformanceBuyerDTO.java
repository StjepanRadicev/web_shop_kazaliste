package com.ecommerce.project.payload;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class PerformanceBuyerDTO {

    private String userName;

    private String email;

    private Long ticketCount;

    private BigDecimal totalAmount;
}