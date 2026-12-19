package com.ecommerce.project.payload;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class AdminPerformanceDetailsDTO {

    private PerformanceDTO performance;

    private PerformanceStatisticsDTO statistics;

    private Long duration;
}