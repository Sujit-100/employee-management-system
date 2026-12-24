package com.ems.attendance.service;

import com.ems.attendance.entity.EmployeeSnapshot;
import com.ems.attendance.event.EmployeeChangedEvent;
import com.ems.attendance.event.EmployeeEventType;
import com.ems.attendance.repository.EmployeeSnapshotRepository;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class EmployeeSnapshotServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-24T10:00:00Z");

    @Mock
    private EmployeeSnapshotRepository employeeSnapshotRepository;

    @InjectMocks
    private EmployeeSnapshotService employeeSnapshotService;

    @Test
    void shouldCreateSnapshotForNewEmployee() {

        when(employeeSnapshotRepository.findById(7L))
                .thenReturn(Optional.empty());

        employeeSnapshotService.apply(event(EmployeeEventType.CREATED, NOW));

        verify(employeeSnapshotRepository).save(argThat(snapshot ->
                snapshot.getEmployeeId().equals(7L)
                        && snapshot.getName().equals("Asha")
                        && snapshot.isActive()));
    }

    @Test
    void shouldMarkDeletedEmployeeInactive() {

        EmployeeSnapshot snapshot = existing();

        employeeSnapshotService.apply(
                event(EmployeeEventType.DELETED, NOW.plusSeconds(1)));

        assertFalse(snapshot.isActive());
        verify(employeeSnapshotRepository).save(snapshot);
    }

    // Example: an old CREATED event is delivered again after DELETED
    @Test
    void shouldIgnoreOlderEvent() {

        EmployeeSnapshot snapshot = existing();
        snapshot.setActive(false);

        employeeSnapshotService.apply(
                event(EmployeeEventType.CREATED, NOW.minusSeconds(1)));

        assertFalse(snapshot.isActive());
        verify(employeeSnapshotRepository, never()).save(any());
    }

    private EmployeeSnapshot existing() {

        EmployeeSnapshot snapshot = new EmployeeSnapshot();
        snapshot.setEmployeeId(7L);
        snapshot.setActive(true);
        snapshot.setLastEventAt(NOW);

        when(employeeSnapshotRepository.findById(7L))
                .thenReturn(Optional.of(snapshot));

        return snapshot;
    }

    private EmployeeChangedEvent event(EmployeeEventType type, Instant at) {
        return new EmployeeChangedEvent("e-1", type, 7L, "Asha", "IT", at);
    }
}
