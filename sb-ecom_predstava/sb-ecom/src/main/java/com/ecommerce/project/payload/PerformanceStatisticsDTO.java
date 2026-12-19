package com.ecommerce.project.payload;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class PerformanceStatisticsDTO {

    private Integer totalSeats;

    private Long soldTickets;

    private Integer availableSeats;

    private Integer heldSeats;

    private BigDecimal totalRevenue;

    private BigDecimal occupancyPercentage;
}