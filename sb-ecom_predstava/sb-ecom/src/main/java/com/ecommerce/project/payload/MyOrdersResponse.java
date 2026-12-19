package com.ecommerce.project.payload;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class MyOrdersResponse {

    private OrderResponse orders;

    private Long totalOrders;

    private Long totalTickets;
}