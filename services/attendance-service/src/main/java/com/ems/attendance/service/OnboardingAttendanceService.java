package com.ems.attendance.service;

import com.ems.attendance.event.AttendanceCommand;
import com.ems.attendance.event.EmployeeChangedEvent;
import com.ems.attendance.event.EmployeeEventType;
import com.ems.attendance.event.OnboardingReply;
import com.ems.attendance.event.OnboardingReplyType;

import org.springframework.stereotype.Service;

import java.time.DayOfWeek;

@Service
public class OnboardingAttendanceService {

    private final EmployeeSnapshotService employeeSnapshotService;

    public OnboardingAttendanceService(
            EmployeeSnapshotService employeeSnapshotService) {
        this.employeeSnapshotService = employeeSnapshotService;
    }

    // Safe to repeat: the same command always gives the same answer, and
    // EmployeeSnapshotService ignores data that is older than its copy
    public OnboardingReply handle(AttendanceCommand command) {

        DayOfWeek day = command.joiningDate().getDayOfWeek();

        if (day == DayOfWeek.SATURDAY || day == DayOfWeek.SUNDAY) {
            return new OnboardingReply(command.onboardingId(),
                    OnboardingReplyType.ATTENDANCE_REJECTED,
                    "Joining date must be a working day");
        }

        employeeSnapshotService.apply(new EmployeeChangedEvent(
                command.onboardingId(),
                EmployeeEventType.CREATED,
                command.employeeId(),
                command.name(),
                command.department(),
                command.occurredAt()
        ));

        return new OnboardingReply(command.onboardingId(),
                OnboardingReplyType.ATTENDANCE_REGISTERED, null);
    }
}
