package com.ecommerce.project.controller;

import com.ecommerce.project.config.AppConstants;
import com.ecommerce.project.exception.APIException;
import com.ecommerce.project.model.OrderHistoryFilter;
import com.ecommerce.project.payload.*;
import com.ecommerce.project.service.OrderService;
import com.ecommerce.project.service.StripeService;
import com.ecommerce.project.util.AuthUtil;
import com.stripe.exception.StripeException;
import com.stripe.model.PaymentIntent;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;

@RestController
@RequestMapping("/api")
public class OrderController {

    @Autowired
    private AuthUtil authUtil;

    @Autowired
    private OrderService orderService;

    @Autowired
    private StripeService stripeService;

    @PostMapping("/order/users/payments/{paymentMethod}")
    public ResponseEntity<OrderDTO> orderPerformances(@PathVariable String paymentMethod, @RequestBody OrderRequestDTO orderRequestDTO) {
        String emailId = authUtil.loggedInEmail();
        OrderDTO order = orderService.placeOrder(
                emailId,
                orderRequestDTO.getAddressId(),
                paymentMethod,
                orderRequestDTO.getPgName(),
                orderRequestDTO.getPgPaymentId(),
                orderRequestDTO.getPgStatus(),
                orderRequestDTO.getPgResponseMessage()
        );

        if ("Stripe".equalsIgnoreCase(paymentMethod)) {

            try {
                PaymentIntent intent = stripeService.retrievePaymentIntent(
                        orderRequestDTO.getPgPaymentId()
                );

                if ("requires_capture".equals(intent.getStatus())) {


                    System.out.println("Stripe status prije capture: " + intent.getStatus());

                    intent = stripeService.capturePaymentIntent(intent.getId());

                    System.out.println("Stripe status nakon capture: " + intent.getStatus());
                }

                if (!"succeeded".equals(intent.getStatus())) {
                    throw new APIException(
                            "Stripe plaćanje nije uspješno završeno."
                    );
                }

                orderService.confirmStripePayment(intent.getId());

            } catch (StripeException e) {
                throw new APIException(
                        "Greška prilikom Stripe naplate: " + e.getMessage()
                );
            }
        }

        return new ResponseEntity<OrderDTO>(order, HttpStatus.CREATED);
    }

    @PostMapping("/order/stripe-client-secret")
    public ResponseEntity<String> createStripeClientSecret(@RequestBody StripePaymentDto stripePaymentDto) throws StripeException {

        PaymentIntent paymentIntent = stripeService.paymentIntent(stripePaymentDto);

        return new ResponseEntity<>(paymentIntent.getClientSecret(), HttpStatus.CREATED);
    }


    @GetMapping("/admin/orders")
    public ResponseEntity<OrderResponse> getAllOrders(

            @RequestParam(defaultValue = "0")
            Integer pageNumber,

            @RequestParam(defaultValue = "10")
            Integer pageSize,

            @RequestParam(defaultValue = "orderDate")
            String sortBy,

            @RequestParam(defaultValue = "desc")
            String sortOrder,

            @RequestParam(defaultValue = "")
            String search,

            @RequestParam(required = false)
            Long showId,

            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate dateFrom,

            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate dateTo
    ) {

        OrderResponse orderResponse =
                orderService.getAllOrders(
                        pageNumber,
                        pageSize,
                        sortBy,
                        sortOrder,
                        search,
                        showId,
                        dateFrom,
                        dateTo
                );

        return ResponseEntity.ok(orderResponse);
    }


    @GetMapping("/admin/users/{userId}/orders")
    public ResponseEntity<OrderResponse> getOrdersByUserId(
            @PathVariable Long userId,

            @RequestParam(defaultValue = "0") Integer pageNumber,
            @RequestParam(defaultValue = "10") Integer pageSize,
            @RequestParam(defaultValue = "orderDate") String sortBy,
            @RequestParam(defaultValue = "desc") String sortOrder
    ) {

        OrderResponse orderResponse = orderService.getOrdersByUserId(
                userId,
                pageNumber,
                pageSize,
                sortBy,
                sortOrder
        );

        return ResponseEntity.ok(orderResponse);
    }


    @GetMapping("/user/orders")
    public ResponseEntity<MyOrdersResponse> getMyOrders(

            @RequestParam(defaultValue = "0")
            @Min(0) Integer pageNumber,

            @RequestParam(defaultValue = "10")
            @Min(1) @Max(100) Integer pageSize,

            @RequestParam(defaultValue = "ALL")
            OrderHistoryFilter filter
    ) {

        String email = authUtil.loggedInEmail();

        MyOrdersResponse response =
                orderService.getMyOrders(
                        email,
                        pageNumber,
                        pageSize,
                        filter
                );

        return ResponseEntity.ok(response);
    }


    @GetMapping("/user/orders/{orderId}")
    public ResponseEntity<OrderDTO> getMyOrderDetails(
            @PathVariable Long orderId
    ) {

        String email = authUtil.loggedInEmail();

        OrderDTO response =
                orderService.getMyOrderDetails(
                        email,
                        orderId
                );

        return ResponseEntity.ok(response);
    }


    @GetMapping("/user/orders/{orderId}/tickets/pdf")
    public ResponseEntity<byte[]> downloadAllTickets(

            @PathVariable Long orderId
    ) {

        String email = authUtil.loggedInEmail();

        byte[] pdf = orderService.generateMyTicketsPdf(
                email,
                orderId,
                null
        );

        String filename =
                "ulaznice-" + orderId + ".pdf";

        return ResponseEntity.ok()

                .contentType(MediaType.APPLICATION_PDF)

                .header(
                        HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"" +
                                filename + "\""
                )

                .header(
                        HttpHeaders.CACHE_CONTROL,
                        "no-store"
                )

                .body(pdf);
    }


    @GetMapping(
            "/user/orders/{orderId}/performances/{performanceId}/tickets/pdf"
    )
    public ResponseEntity<byte[]> downloadPerformanceTickets(

            @PathVariable Long orderId,

            @PathVariable Long performanceId
    ) {

        String email = authUtil.loggedInEmail();

        byte[] pdf = orderService.generateMyTicketsPdf(
                email,
                orderId,
                performanceId
        );

        String filename =
                "ulaznica-" +
                        orderId + "-" +
                        performanceId + ".pdf";

        return ResponseEntity.ok()

                .contentType(MediaType.APPLICATION_PDF)

                .header(
                        HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"" +
                                filename + "\""
                )

                .header(
                        HttpHeaders.CACHE_CONTROL,
                        "no-store"
                )

                .body(pdf);
    }
}











































