package com.ecommerce.project.repositories;

import com.ecommerce.project.model.OrderItem;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface OrderItemRepository extends JpaRepository<OrderItem, Long> {



    @Query("""
    SELECT COUNT(oi)
    FROM OrderItem oi
    WHERE oi.order.orderStatus = 'PAID'
    """)
    Long countSoldTickets();



    @Query("""
    SELECT
        YEAR(oi.order.orderDate),
        MONTH(oi.order.orderDate),
        COUNT(oi)
    FROM OrderItem oi
    WHERE oi.order.orderStatus = 'PAID'
    GROUP BY
        YEAR(oi.order.orderDate),
        MONTH(oi.order.orderDate)
    ORDER BY
        YEAR(oi.order.orderDate),
        MONTH(oi.order.orderDate)
    """)
    List<Object[]> getMonthlySoldTickets();

    boolean existsByPerformanceSeat_Performance_PerformanceId(
            Long performanceId
    );

    @Query("""
    SELECT COUNT(DISTINCT oi.performanceSeat.performanceSeatId)
    FROM OrderItem oi
    WHERE oi.performanceSeat.performance.performanceId = :performanceId
      AND oi.order.orderStatus = 'PAID'
    """)
    Long countSoldTicketsByPerformanceId(
            @Param("performanceId") Long performanceId
    );


    @Query("""
    SELECT COALESCE(SUM(oi.orderedPerformancePrice), 0.0)
    FROM OrderItem oi
    WHERE oi.performanceSeat.performance.performanceId = :performanceId
      AND oi.order.orderStatus = 'PAID'
    """)
    Double getRevenueByPerformanceId(
            @Param("performanceId") Long performanceId
    );

    @Query(
            value = """
        SELECT
            u.userName,
            o.email,
            COUNT(oi),
            SUM(oi.orderedPerformancePrice)
        FROM OrderItem oi
        JOIN oi.order o
        LEFT JOIN User u ON u.email = o.email
        WHERE oi.performanceSeat.performance.performanceId = :performanceId
          AND o.orderStatus = 'PAID'
          AND (
              :search = ''
              OR LOWER(o.email) LIKE LOWER(CONCAT('%', :search, '%'))
              OR LOWER(u.userName) LIKE LOWER(CONCAT('%', :search, '%'))
          )
        GROUP BY u.userName, o.email
        ORDER BY u.userName ASC, o.email ASC
        """,
            countQuery = """
        SELECT COUNT(DISTINCT o.email)
        FROM OrderItem oi
        JOIN oi.order o
        LEFT JOIN User u ON u.email = o.email
        WHERE oi.performanceSeat.performance.performanceId = :performanceId
          AND o.orderStatus = 'PAID'
          AND (
              :search = ''
              OR LOWER(o.email) LIKE LOWER(CONCAT('%', :search, '%'))
              OR LOWER(u.userName) LIKE LOWER(CONCAT('%', :search, '%'))
          )
        """
    )
    Page<Object[]> findPerformanceBuyers(
            @Param("performanceId") Long performanceId,
            @Param("search") String search,
            Pageable pageable
    );



    @Query("""
    SELECT COUNT(oi)
    FROM OrderItem oi
    WHERE oi.order.email = :email
      AND oi.order.orderStatus = 'PAID'
    """)
    Long countPurchasedTicketsByEmail(
            @Param("email") String email
    );

//    @Query("""
//            SELECT COALESCE(SUM(oi.quantity), 0)
//            FROM OrderItem oi
//            WHERE oi.performance.performanceId = :performanceId
//            """)
//    Integer findTotalOrderedByPerformanceId(@Param("performanceId") Long performanceId);

}
