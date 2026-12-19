package com.ecommerce.project.service;

import com.ecommerce.project.config.DemoUsersProperties;
import com.ecommerce.project.email.EmailService;
import com.ecommerce.project.exception.APIException;
import com.ecommerce.project.exception.ResourceNotFoundException;
import com.ecommerce.project.model.*;
import com.ecommerce.project.payload.*;
import com.ecommerce.project.repositories.*;
import com.stripe.exception.StripeException;
import com.stripe.model.PaymentIntent;
import org.modelmapper.ModelMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.server.ResponseStatusException;

import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Service
public class OrderServiceImpl implements OrderService{

    @Autowired
    private CartRepository cartRepository;

    @Autowired
    private AddressRepository addressRepository;

    @Autowired
    private PaymentRepository paymentRepository;

    @Autowired
    private OrderRepository orderRepository;

    @Autowired
    private OrderItemRepository orderItemRepository;

    @Autowired
    private PerformanceSeatRepository performanceseatRepository;

    @Autowired
    private CartItemRepository cartItemRepository;

    @Autowired
    private CartService cartService;

    @Autowired
    private ModelMapper modelMapper;

    @Autowired
    private StripeService stripeService;

    @Autowired
    private  EmailService emailService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private TicketPdfService ticketPdfService;

    @Autowired
    private PlatformTransactionManager transactionManager;

    private static final Logger log =
            LoggerFactory.getLogger(OrderServiceImpl.class);

    @Override
    @Transactional
    public OrderDTO placeOrder(String emailId, Long addressId, String paymentMethod, String pgName, String pgPaymentId, String pgStatus, String pgResponseMessage) {



        // Zaključavanje korisničkog zapisa
        User user = userRepository.findByEmailForUpdate(emailId)
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "User", "email", emailId
                        )
                );

        // Provjera statusa korisničkog računa
        if (user.isBlocked()) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Vaš korisnički račun je blokiran."
            );
        }


        {
            if ("Stripe".equalsIgnoreCase(paymentMethod)) {

                if (pgPaymentId == null || pgPaymentId.isBlank()) {
                    throw new APIException("Stripe PaymentIntent ID nije dostavljen.");
                }

                Optional<Order> existingOrder =
                        orderRepository.findByPayment_PgPaymentId(pgPaymentId);

                if (existingOrder.isPresent()) {

                    Order order = existingOrder.get();

                    if (!order.getEmail().equals(emailId)) {
                        throw new APIException(
                                "Ovo Stripe plaćanje ne pripada korisniku."
                        );
                    }

                    if ("PAID".equals(order.getOrderStatus())) {
                        return modelMapper.map(order, OrderDTO.class);
                    }

                    if ("PENDING_PAYMENT".equals(order.getOrderStatus())) {
                        return modelMapper.map(order, OrderDTO.class);
                    }

                    throw new APIException("Narudžba ima neispravan status.");
                }
            }


            // Košarica

            Cart userCart = cartRepository.findCartByEmail(emailId);

            if (userCart == null) {
                throw new ResourceNotFoundException("Cart", "email", emailId);
            }

            Cart cart = cartRepository.findByIdForUpdate(userCart.getCartId())
                    .orElseThrow(() ->
                            new ResourceNotFoundException(
                                    "Cart", "cartId", userCart.getCartId()
                            )
                    );

            List<CartItem> cartItems = new ArrayList<>(cart.getCartItems());

            if (cartItems.isEmpty()) {
                throw new APIException("Košarica je prazna!");
            }

            // 1. Zaključaj i provjeri sva sjedala
            LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);

            for (CartItem item : cartItems) {

                PerformanceSeat seat = performanceseatRepository
                        .findByIdForUpdate(
                                item.getPerformanceSeat().getPerformanceSeatId()
                        )
                        .orElseThrow(() -> new APIException("Sjedalo ne postoji!"));

                if (seat.getStatus() != PerformanceSeatStatus.HELD
                        || seat.getHeldUntil() == null
                        || !seat.getHeldUntil().isAfter(now)
                        || !cart.getCartId().equals(seat.getHeldByCartId())) {

                    throw new APIException(
                            "Rezervacija je istekla. Odaberite sjedala ponovno!"
                    );
                }
            }

            // Stripe

            if ("Stripe".equalsIgnoreCase(paymentMethod)) {

                PaymentIntent intent;

                try {
                    intent = stripeService.retrievePaymentIntent(pgPaymentId);
                } catch (StripeException e) {
                    throw new APIException("Nije moguće provjeriti Stripe plaćanje.");
                }

                if (!"requires_capture".equals(intent.getStatus())) {
                    throw new APIException("Stripe plaćanje nije autorizirano.");
                }

                long expectedAmount = Math.round(cart.getTotalPrice() * 100);

                if (!Long.valueOf(expectedAmount).equals(intent.getAmount())
                        || !"eur".equalsIgnoreCase(intent.getCurrency())) {
                    throw new APIException("Iznos Stripe plaćanja nije ispravan.");
                }

                if (!cart.getCartId().toString().equals(intent.getMetadata().get("cartId"))
                        || !emailId.equals(intent.getMetadata().get("userEmail"))) {

                    throw new APIException(
                            "Stripe plaćanje ne pripada ovoj košarici."
                    );
                }
            }


            // 2. Provjeri adresu
//            Address address = addressRepository.findById(addressId)
//                    .orElseThrow(() ->
//                            new ResourceNotFoundException(
//                                    "Address", "addressId", addressId
//                            )
//                    );

            // 2. Adresa je opcionalna
            Address address = null;

            if (addressId != null) {
                address = addressRepository.findById(addressId)
                        .orElseThrow(() ->
                                new ResourceNotFoundException(
                                        "Address", "addressId", addressId
                                )
                        );
            }
            // 3. Kreiraj narudžbu
            Order order = new Order();
            order.setEmail(emailId);
            order.setOrderDate(LocalDateTime.now());
            order.setTotalAmount(cart.getTotalPrice());
            order.setOrderStatus(
                    "Stripe".equalsIgnoreCase(paymentMethod)
                            ? "PENDING_PAYMENT"
                            : "Order Accepted !"
            );
            order.setAddress(address);

            Payment payment = new Payment(
                    paymentMethod,
                    pgPaymentId,
                    "Stripe".equalsIgnoreCase(paymentMethod)
                            ? "requires_capture"
                            : pgStatus,
                    pgResponseMessage,
                    pgName
            );

            payment.setOrder(order);
            payment = paymentRepository.save(payment);
            order.setPayment(payment);

            Order savedOrder = orderRepository.save(order);

            // 4. Pripremi OrderItem i OrderItemDTO
            List<OrderItem> orderItems = new ArrayList<>();
            List<OrderItemDTO> itemDTOs = new ArrayList<>();

            for (CartItem item : cartItems) {

                PerformanceSeat seat = item.getPerformanceSeat();

                OrderItem orderItem = new OrderItem();
                orderItem.setPerformanceSeat(seat);
                orderItem.setDiscount(item.getDiscount());
                orderItem.setOrderedPerformancePrice(item.getPerformancePrice());
                orderItem.setOrder(savedOrder);
                orderItems.add(orderItem);

                OrderItemDTO dto = new OrderItemDTO();
                dto.setRowLabel(seat.getSeat().getRowLabel());
                dto.setSeatNumber(seat.getSeat().getSeatNumber());
                dto.setOrderedPerformancePrice(item.getPerformancePrice());
                dto.setDiscount(item.getDiscount());
                itemDTOs.add(dto);
            }

            orderItemRepository.saveAll(orderItems);

            // 5. Označi sjedala kao SOLD i očisti košaricu
            for (CartItem item : cartItems) {

                PerformanceSeat seat = item.getPerformanceSeat();

                seat.setStatus(PerformanceSeatStatus.SOLD);
                seat.setHeldByCartId(null);
                seat.setHeldUntil(null);

                performanceseatRepository.save(seat);

                cartItemRepository.delete(item);
            }

            cart.getCartItems().clear();
            cart.setTotalPrice(0.0);

            // 6. Vrati potvrdu narudžbe
            OrderDTO orderDTO = modelMapper.map(savedOrder, OrderDTO.class);
            orderDTO.setAddressId(addressId);
            orderDTO.setOrderItems(itemDTOs);

            return orderDTO;
        }
    }


    @Override
    @Transactional
    public void confirmStripePayment(String paymentIntentId) {

        Order order = orderRepository
                .findByPayment_PgPaymentId(paymentIntentId)
                .orElseThrow(() -> new APIException(
                        "Narudžba za Stripe plaćanje nije pronađena."
                ));

        // Sprječava ponovno slanje za već potvrđenu narudžbu
        if ("PAID".equals(order.getOrderStatus())) {
            return;
        }

        order.setOrderStatus("PAID");
        order.getPayment().setPgStatus("succeeded");

        orderRepository.save(order);

        // E-mail se šalje tek nakon uspješnog COMMIT-a
        sendConfirmationAfterCommit(order);
    }


    @Override
    @Transactional(readOnly = true)
    public OrderResponse getAllOrders(
            Integer pageNumber,
            Integer pageSize,
            String sortBy,
            String sortOrder,
            String search,
            Long showId,
            LocalDate dateFrom,
            LocalDate dateTo
    ) {

        // Provjera raspona datuma
        if (dateFrom != null
                && dateTo != null
                && dateFrom.isAfter(dateTo)) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Početni datum ne može biti nakon završnog datuma."
            );
        }

        // Priprema pojma za pretraživanje
        String searchTerm =
                search == null ? "" : search.trim();

        // Priprema raspona datuma
        LocalDateTime from = dateFrom != null
                ? dateFrom.atStartOfDay()
                : null;

        LocalDateTime to = dateTo != null
                ? dateTo.plusDays(1).atStartOfDay()
                : null;

        // Sortiranje
        Sort sortByAndOrder = sortOrder.equalsIgnoreCase("asc")
                ? Sort.by(sortBy).ascending()
                : Sort.by(sortBy).descending();

        // Paginacija
        Pageable pageDetails = PageRequest.of(
                pageNumber,
                pageSize,
                sortByAndOrder
        );

        // Dohvaćanje filtriranih kupnji
        Page<Order> pageOrders =
                orderRepository.findAdminOrders(
                        searchTerm,
                        showId,
                        from,
                        to,
                        pageDetails
                );

        // Mapiranje
        List<OrderDTO> orderDTOs = pageOrders.getContent()
                .stream()
                .map(this::mapAdminOrderToDTO)
                .toList();

        OrderResponse orderResponse = new OrderResponse();

        orderResponse.setContent(orderDTOs);
        orderResponse.setPageNumber(pageOrders.getNumber());
        orderResponse.setPageSize(pageOrders.getSize());
        orderResponse.setTotalElements(pageOrders.getTotalElements());
        orderResponse.setTotalPages(pageOrders.getTotalPages());
        orderResponse.setLastPage(pageOrders.isLast());

        return orderResponse;
    }



    private void sendConfirmationAfterCommit(Order order) {

        String customerEmail = order.getEmail();
        Long orderId = order.getOrderId();
        Double totalAmount = order.getTotalAmount();

        TransactionSynchronizationManager.registerSynchronization(
                new TransactionSynchronization() {

                    @Override
                    public void afterCommit() {

                        try {

                            // Zasebna transakcija za dohvaćanje
                            // podataka potrebnih za PDF
                            TransactionTemplate transactionTemplate =
                                    new TransactionTemplate(
                                            transactionManager
                                    );

                            transactionTemplate.setPropagationBehavior(
                                    TransactionDefinition.PROPAGATION_REQUIRES_NEW
                            );

                            transactionTemplate.setReadOnly(true);

                            OrderDTO orderDTO =
                                    transactionTemplate.execute(status ->
                                            getMyOrderDetails(
                                                    customerEmail,
                                                    orderId
                                            )
                                    );

                            // Generiranje PDF-a za sve izvedbe kupnje
                            byte[] pdfTickets =
                                    ticketPdfService.generateTickets(
                                            orderDTO,
                                            null
                                    );

                            // Slanje potvrde kupnje s PDF privitkom
                            emailService.sendOrderConfirmation(
                                    customerEmail,
                                    orderId,
                                    totalAmount,
                                    pdfTickets
                            );

                            log.info(
                                    "Potvrda kupnje s PDF ulaznicama poslana za narudžbu #{}",
                                    orderId
                            );

                        } catch (Exception e) {

                            log.error(
                                    "Greška prilikom generiranja ili slanja ulaznica za narudžbu #{}",
                                    orderId,
                                    e
                            );
                        }
                    }
                }
        );
    }

    @Transactional(readOnly = true)
    @Override
    public OrderResponse getOrdersByUserId(
            Long userId,
            Integer pageNumber,
            Integer pageSize,
            String sortBy,
            String sortOrder) {

        User user = userRepository.findById(userId)
                .orElseThrow(() ->
                        new ResourceNotFoundException("User", "userId", userId)
                );

        Sort sortByAndOrder = sortOrder.equalsIgnoreCase("asc")
                ? Sort.by(sortBy).ascending()
                : Sort.by(sortBy).descending();

        Pageable pageDetails = PageRequest.of(
                pageNumber,
                pageSize,
                sortByAndOrder
        );

        Page<Order> pageOrders =
                orderRepository.findByEmailIgnoreCaseAndOrderStatus(
                        user.getEmail(),
                        "PAID",
                        pageDetails
                );

        List<OrderDTO> orderDTOs = pageOrders.getContent()
                .stream()
                .map(this::mapAdminOrderToDTO)
                .toList();

        OrderResponse orderResponse = new OrderResponse();

        orderResponse.setContent(orderDTOs);
        orderResponse.setPageNumber(pageOrders.getNumber());
        orderResponse.setPageSize(pageOrders.getSize());
        orderResponse.setTotalElements(pageOrders.getTotalElements());
        orderResponse.setTotalPages(pageOrders.getTotalPages());
        orderResponse.setLastPage(pageOrders.isLast());

        return orderResponse;
    }


    private OrderItemDTO mapOrderItemToDTO(OrderItem item) {

        OrderItemDTO dto = new OrderItemDTO();

        PerformanceSeat performanceSeat = item.getPerformanceSeat();

        Performance performance = performanceSeat.getPerformance();

        Seat seat = performanceSeat.getSeat();

        // Podaci o izvedbi
        dto.setPerformanceId(performance.getPerformanceId());

        dto.setPerformanceName(
                performance.getShow().getShowName()
        );

        dto.setHallName(
                performance.getHall().getName()
        );

        dto.setPerformanceDateTime(
                performance.getLocalDateTime()
        );

        // Podaci o sjedalu
        dto.setSection(seat.getSection());

        dto.setRowLabel(seat.getRowLabel());

        dto.setSeatNumber(seat.getSeatNumber());

        // Podaci o cijeni prilikom kupnje
        dto.setDiscount(item.getDiscount());

        dto.setOrderedPerformancePrice(
                item.getOrderedPerformancePrice()
        );

        return dto;
    }


    private OrderDTO mapAdminOrderToDTO(Order order) {

        OrderDTO dto = new OrderDTO();

        // Osnovni podaci o narudžbi
        dto.setOrderId(order.getOrderId());
        dto.setEmail(order.getEmail());
        dto.setOrderDate(order.getOrderDate());
        dto.setTotalAmount(order.getTotalAmount());
        dto.setOrderStatus(order.getOrderStatus());

        // Dohvaćanje korisničkog imena prema e-mailu
        String userName = userRepository.findByEmail(order.getEmail())
                .map(User::getUserName)
                .orElse(null);

        dto.setUserName(userName);

        // Podaci o adresi
        if (order.getAddress() != null) {
            dto.setAddressId(order.getAddress().getAddressId());
        }

        // Podaci o plaćanju
        if (order.getPayment() != null) {
            dto.setPayment(
                    modelMapper.map(
                            order.getPayment(),
                            PaymentDTO.class
                    )
            );
        }

        // Ručno mapiranje ulaznica
        List<OrderItemDTO> itemDTOs = order.getOrderItems()
                .stream()
                .map(this::mapOrderItemToDTO)
                .toList();

        dto.setOrderItems(itemDTOs);

        return dto;
    }


    @Override
    @Transactional(readOnly = true)
    public MyOrdersResponse getMyOrders(
            String email,
            Integer pageNumber,
            Integer pageSize,
            OrderHistoryFilter filter
    ) {

        // 1. Sortiranje od najnovije kupnje
        Sort sort = Sort.by(
                Sort.Order.desc("orderDate"),
                Sort.Order.desc("orderId")
        );

        // 2. Paginacija
        Pageable pageable = PageRequest.of(
                pageNumber,
                pageSize,
                sort
        );

        // 3. Dohvaćanje vlastitih kupnji
        Page<Order> pageOrders =
                orderRepository.findMyOrders(
                        email,
                        filter.name(),
                        LocalDateTime.now(),
                        pageable
                );

        // 4. Mapiranje kupnji
        List<OrderDTO> orderDTOs =
                pageOrders.getContent()
                        .stream()
                        .map(this::mapMyOrderToDTO)
                        .toList();

        // 5. Priprema paginiranog odgovora
        OrderResponse orderResponse =
                new OrderResponse();

        orderResponse.setContent(orderDTOs);

        orderResponse.setPageNumber(
                pageOrders.getNumber()
        );

        orderResponse.setPageSize(
                pageOrders.getSize()
        );

        orderResponse.setTotalElements(
                pageOrders.getTotalElements()
        );

        orderResponse.setTotalPages(
                pageOrders.getTotalPages()
        );

        orderResponse.setLastPage(
                pageOrders.isLast()
        );

        // 6. Ukupan broj plaćenih kupnji
        long totalOrders =
                orderRepository.countByEmailAndOrderStatus(
                        email,
                        "PAID"
                );

        // 7. Ukupan broj kupljenih ulaznica
        long totalTickets =
                orderItemRepository.countPurchasedTicketsByEmail(
                        email
                );

        // 8. Konačan odgovor
        return new MyOrdersResponse(
                orderResponse,
                totalOrders,
                totalTickets
        );
    }



    @Override
    @Transactional(readOnly = true)
    public OrderDTO getMyOrderDetails(
            String email,
            Long orderId
    ) {

        Order order = orderRepository
                .findByOrderIdAndEmailAndOrderStatus(
                        orderId,
                        email,
                        "PAID"
                )
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "Order",
                                "orderId",
                                orderId
                        )
                );

        return mapMyOrderToDTO(order);
    }

    private OrderDTO mapMyOrderToDTO(Order order) {

        OrderDTO dto = new OrderDTO();

        // Osnovni podaci kupnje
        dto.setOrderId(order.getOrderId());

        dto.setOrderDate(order.getOrderDate());

        dto.setTotalAmount(order.getTotalAmount());

        dto.setOrderStatus(order.getOrderStatus());

        // Mapiranje kupljenih ulaznica
        List<OrderItemDTO> orderItems =
                order.getOrderItems()
                        .stream()
                        .map(this::mapOrderItemToDTO)
                        .toList();

        dto.setOrderItems(orderItems);

        return dto;
    }


    @Override
    @Transactional(readOnly = true)
    public byte[] generateMyTicketsPdf(
            String email,
            Long orderId,
            Long performanceId
    ) {

        // Provjera vlasništva i statusa kupnje
        OrderDTO order = getMyOrderDetails(
                email,
                orderId
        );

        // Generiranje PDF-a
        return ticketPdfService.generateTickets(
                order,
                performanceId
        );
    }
}





































