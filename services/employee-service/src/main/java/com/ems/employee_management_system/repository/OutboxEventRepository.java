package com.ems.employee_management_system.repository;

import com.ems.employee_management_system.entity.OutboxDestination;
import com.ems.employee_management_system.entity.OutboxEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

public interface OutboxEventRepository
        extends JpaRepository<OutboxEvent, Long> {

    // Oldest unsent events first
    List<OutboxEvent> findTop100ByDestinationAndPublishedAtIsNullOrderById(
            OutboxDestination destination);

    // Unsent events have no publishedAt, so they are never deleted
    @Modifying
    @Transactional
    @Query("delete from OutboxEvent e where e.publishedAt < :before")
    int deletePublishedBefore(Instant before);
}
