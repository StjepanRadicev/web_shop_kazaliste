package com.ecommerce.project.repositories;


import com.ecommerce.project.model.Performance;
import jakarta.persistence.LockModeType;
import jakarta.persistence.QueryHint;
import jakarta.validation.constraints.FutureOrPresent;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface PerformanceRepository extends JpaRepository<Performance, Long>, JpaSpecificationExecutor<Performance> {

    List<Performance> findByShow_Category_CategoryId(Long categoryId);

    List<Performance> findByShow_Category_CategoryNameOrderByPriceAsc(String name);

    //List<Performance> findByPerformanceNameContainingIgnoreCase(String keyword);

    //Performance findByPerformanceNameIgnoreCase(String performanceName);

    @Query(value = """
            SELECT * FROM performance WHERE local_date_time > NOW()""", nativeQuery = true)
    Performance findActivePerformance();

    @Modifying
    @Query("""
    UPDATE Performance p
    SET p.status = 'FINISHED',
        p.version = p.version + 1
    WHERE p.status IN ('PUBLISHED', 'SOLD_OUT')
      AND p.localDateTime <= :now
    """)
    int markFinished(@Param("now") LocalDateTime now);

    @Query("""
        SELECT p 
        FROM Performance p 
        WHERE p.localDateTime BETWEEN :start AND :end
        """)
    List<Performance> findByHourRange(LocalDateTime start, LocalDateTime end);

    @Query(value = """
        SELECT p.*
        FROM performance p
        JOIN shows s ON p.show_id = s.show_id
        WHERE :newStart < (p.local_date_time + s.duration * INTERVAL '1 minute')
          AND :newEnd > p.local_date_time AND p.hall_id = :hallId
        """, nativeQuery = true)
    List<Performance> findOverlappingPerformances(
            @Param("newStart") LocalDateTime newStart,
            @Param("newEnd") LocalDateTime newEnd,
            @Param("hallId") Long hallId
            //@Param("performanceId") Long performanceId
    );

    boolean existsByUser_UserId(Long userId);

    boolean existsByShow_ShowId(Long showId);

    @Modifying
    @Query("""
    UPDATE Performance p
    SET p.status = 'SOLD_OUT',
        p.version = p.version + 1
    WHERE p.status = 'PUBLISHED'
      AND p.localDateTime > :now
      AND p.totalSeats > 0
      AND p.totalSeats = (
          SELECT COUNT(DISTINCT oi.performanceSeat.performanceSeatId)
          FROM OrderItem oi
          WHERE oi.performanceSeat.performance.performanceId = p.performanceId
            AND oi.order.orderStatus = 'PAID'
      )
    """)
    int markSoldOut(@Param("now") LocalDateTime now);


    List<Performance> findByShow_ShowId(Long showId);

    List<Performance> findByHall_HallIdAndLocalDateTimeBefore(
            Long hallId,
            LocalDateTime end
    );
}


