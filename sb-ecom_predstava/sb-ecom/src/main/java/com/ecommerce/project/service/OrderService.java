package com.ecommerce.project.service;

import com.ecommerce.project.model.OrderHistoryFilter;
import com.ecommerce.project.payload.MyOrdersResponse;
import com.ecommerce.project.payload.OrderDTO;
import com.ecommerce.project.payload.OrderResponse;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;

public interface OrderService {

    @Transactional
    OrderDTO placeOrder(String emailId, Long addressId, String paymentMethod, String pgName, String pgPaymentId, String pgStatus, String pgResponseMessage);

    void confirmStripePayment(String paymentIntentId);

    OrderResponse getAllOrders(
            Integer pageNumber,
            Integer pageSize,
            String sortBy,
            String sortOrder,
            String search,
            Long showId,
            LocalDate dateFrom,
            LocalDate dateTo
    );

    OrderResponse getOrdersByUserId (Long userId, Integer pageNumber, Integer pageSize, String sortBy, String sortOrder );


    MyOrdersResponse getMyOrders(
            String email,
            Integer pageNumber,
            Integer pageSize,
            OrderHistoryFilter filter
    );

    OrderDTO getMyOrderDetails(
            String email,
            Long orderId
    );


    byte[] generateMyTicketsPdf(
            String email,
            Long orderId,
            Long performanceId
    );
}
