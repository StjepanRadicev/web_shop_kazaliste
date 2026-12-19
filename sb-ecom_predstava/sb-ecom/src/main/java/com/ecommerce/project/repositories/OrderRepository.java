package com.ecommerce.project.repositories;

import com.ecommerce.project.model.Order;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface OrderRepository extends JpaRepository<Order, Long> {

    Optional<Order> findByPayment_PgPaymentId(String pgPaymentId);

    @Query("SELECT COALESCE(SUM(o.totalAmount), 0) FROM Order o")
    Double getTotalRevenue();


    @Query("""
    SELECT COALESCE(SUM(o.totalAmount), 0)
    FROM Order o
    WHERE o.orderStatus = 'PAID'
    """)
    Double getTotalPaidRevenue();



    @Query("""
    SELECT YEAR(o.orderDate),
           MONTH(o.orderDate),
           SUM(o.totalAmount)
    FROM Order o
    WHERE o.orderStatus = 'PAID'
    GROUP BY YEAR(o.orderDate), MONTH(o.orderDate)
    ORDER BY YEAR(o.orderDate), MONTH(o.orderDate)
    """)
    List<Object[]> getMonthlyRevenue();


    boolean existsByAddress_AddressId(Long addressId);

    Page<Order> findByEmailIgnoreCase(String email, Pageable pageable);

    boolean existsByEmailIgnoreCase(String email);



    boolean existsByEmailIgnoreCaseAndOrderStatus(
            String email,
            String orderStatus
    );

    @Query("""
    SELECT o
    FROM Order o
    WHERE o.orderStatus = 'PAID'

    AND (
        :search = ''
        OR LOWER(o.email) LIKE LOWER(CONCAT('%', :search, '%'))
        OR EXISTS (
            SELECT u.userId
            FROM User u
            WHERE LOWER(u.email) = LOWER(o.email)
            AND LOWER(u.userName)
                LIKE LOWER(CONCAT('%', :search, '%'))
        )
    )

    AND (
        :showId IS NULL
        OR EXISTS (
            SELECT oi.orderItemId
            FROM OrderItem oi
            WHERE oi.order = o
            AND oi.performanceSeat.performance.show.showId = :showId
        )
    )

    AND (
        CAST(:dateFrom AS timestamp) IS NULL
        OR o.orderDate >= :dateFrom
    )

    AND (
        CAST(:dateTo AS timestamp) IS NULL
        OR o.orderDate < :dateTo
    )
    """)
    Page<Order> findAdminOrders(
            @Param("search") String search,
            @Param("showId") Long showId,
            @Param("dateFrom") LocalDateTime dateFrom,
            @Param("dateTo") LocalDateTime dateTo,
            Pageable pageable
    );

    Page<Order> findByEmailIgnoreCaseAndOrderStatus(
            String email,
            String orderStatus,
            Pageable pageable
    );


    @Query("""
    SELECT o
    FROM Order o
    WHERE o.email = :email
      AND o.orderStatus = 'PAID'
      AND (
          :filter = 'ALL'

          OR (
              :filter = 'UPCOMING'
              AND EXISTS (
                  SELECT oi.orderItemId
                  FROM OrderItem oi
                  WHERE oi.order = o
                    AND oi.performanceSeat.performance.localDateTime > :now
              )
          )

          OR (
              :filter = 'PAST'
              AND EXISTS (
                  SELECT oi.orderItemId
                  FROM OrderItem oi
                  WHERE oi.order = o
                    AND oi.performanceSeat.performance.localDateTime <= :now
              )
          )
      )
    """)
    Page<Order> findMyOrders(
            @Param("email") String email,
            @Param("filter") String filter,
            @Param("now") LocalDateTime now,
            Pageable pageable
    );

    Optional<Order> findByOrderIdAndEmailAndOrderStatus(
            Long orderId,
            String email,
            String orderStatus
    );


    long countByEmailAndOrderStatus(
            String email,
            String orderStatus
    );
}
