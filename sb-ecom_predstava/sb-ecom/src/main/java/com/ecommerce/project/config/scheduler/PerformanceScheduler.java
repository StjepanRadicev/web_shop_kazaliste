package com.ecommerce.project.config.scheduler;

import com.ecommerce.project.repositories.PerformanceRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
public class PerformanceScheduler {

    private final PerformanceRepository performanceRepository;

    @Scheduled(fixedDelay = 60000)
    @Transactional
    public void updatePerformanceStatuses() {

        LocalDateTime now = LocalDateTime.now();

        // Izvedbe čiji je termin prošao
        int finished = performanceRepository.markFinished(now);

        // Buduće izvedbe za koje su sve ulaznice plaćene
        int soldOut = performanceRepository.markSoldOut(now);

        if (finished > 0) {
            System.out.println(
                    "Marked as FINISHED: " + finished
            );
        }

        if (soldOut > 0) {
            System.out.println(
                    "Marked as SOLD_OUT: " + soldOut
            );
        }
    }
}