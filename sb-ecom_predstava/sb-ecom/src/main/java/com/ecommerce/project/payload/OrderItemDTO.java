package com.ecommerce.project.payload;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class OrderItemDTO {

    private Long performanceId;

    private String performanceName;

    private String hallName;

    private LocalDateTime performanceDateTime;

    private String section;

    private String rowLabel;

    private Integer seatNumber;

    private double discount;

    private double orderedPerformancePrice;
}
