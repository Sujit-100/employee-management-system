package com.ems.attendance.service;

import com.ems.attendance.entity.EmployeeSnapshot;
import com.ems.attendance.event.EmployeeChangedEvent;
import com.ems.attendance.event.EmployeeEventType;
import com.ems.attendance.repository.EmployeeSnapshotRepository;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class EmployeeSnapshotService {

    private static final Logger log =
            LoggerFactory.getLogger(EmployeeSnapshotService.class);

    private final EmployeeSnapshotRepository employeeSnapshotRepository;

    public EmployeeSnapshotService(
            EmployeeSnapshotRepository employeeSnapshotRepository) {
        this.employeeSnapshotRepository = employeeSnapshotRepository;
    }

    // Kafka can deliver an event more than once. Applying the same event
    // again changes nothing, and an older event never overwrites a newer one.
    @Transactional
    public void apply(EmployeeChangedEvent event) {

        EmployeeSnapshot snapshot = employeeSnapshotRepository
                .findById(event.employeeId())
                .orElseGet(EmployeeSnapshot::new);

        if (snapshot.getLastEventAt() != null
                && event.occurredAt().isBefore(snapshot.getLastEventAt())) {

            log.info("Ignored old {} event for employee {}",
                    event.eventType(), event.employeeId());
            return;
        }

        snapshot.setEmployeeId(event.employeeId());
        snapshot.setName(event.name());
        snapshot.setDepartment(event.department());
        snapshot.setActive(event.eventType() != EmployeeEventType.DELETED);
        snapshot.setLastEventAt(event.occurredAt());

        employeeSnapshotRepository.save(snapshot);

        log.info("Applied {} event for employee {}",
                event.eventType(), event.employeeId());
    }
}
