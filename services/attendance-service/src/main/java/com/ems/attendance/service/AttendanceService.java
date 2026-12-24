
package com.ems.attendance.service;

import com.ems.attendance.dto.AttendanceRequest;
import com.ems.attendance.dto.AttendanceResponse;
import com.ems.attendance.entity.Attendance;
import com.ems.attendance.repository.AttendanceRepository;
import com.ems.attendance.repository.EmployeeSnapshotRepository;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@Service
public class AttendanceService {

    private final AttendanceRepository attendanceRepository;

    private final EmployeeSnapshotRepository employeeSnapshotRepository;

    public AttendanceService(
            AttendanceRepository attendanceRepository,
            EmployeeSnapshotRepository employeeSnapshotRepository) {

        this.attendanceRepository = attendanceRepository;
        this.employeeSnapshotRepository = employeeSnapshotRepository;
    }

    // Create Attendance
    public AttendanceResponse createAttendance(AttendanceRequest request) {

        // Only employees known to be deleted are rejected. Employees created
        // before Kafka was added have no local copy and are still accepted.
        if (employeeSnapshotRepository
                .existsByEmployeeIdAndActiveFalse(request.employeeId())) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Employee no longer exists: " + request.employeeId()
            );
        }

        if (attendanceRepository
                .findByEmployeeIdAndAttendanceDate(
                        request.employeeId(),
                        request.attendanceDate()
                ).isPresent()) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Attendance already exists for this employee on this date"
            );
        }

        Attendance attendance = new Attendance();

        attendance.setEmployeeId(request.employeeId());
        attendance.setAttendanceDate(request.attendanceDate());
        attendance.setCheckInTime(request.checkInTime());
        attendance.setCheckOutTime(request.checkOutTime());
        attendance.setStatus(request.status());

        return toResponse(attendanceRepository.save(attendance));
    }

    // Get All Attendance
    public List<AttendanceResponse> getAllAttendance() {
        return attendanceRepository.findAll()
                .stream()
                .map(this::toResponse)
                .toList();
    }

    // Get Attendance By ID
    public AttendanceResponse getAttendanceById(Long id) {
        Attendance attendance = attendanceRepository.findById(id)
                .orElseThrow(() ->
                        new ResponseStatusException(
                                HttpStatus.NOT_FOUND,
                                "Attendance not found: " + id));

        return toResponse(attendance);
    }

    // Get Attendance By Employee ID
    public List<AttendanceResponse> getAttendanceByEmployeeId(Long employeeId) {
        return attendanceRepository.findByEmployeeId(employeeId)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    // Get Attendance By Date
    public List<AttendanceResponse> getAttendanceByDate(
            java.time.LocalDate date) {
        return attendanceRepository.findByAttendanceDate(date)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    // Update Attendance
    public AttendanceResponse updateAttendance(
            Long id, AttendanceRequest request) {

        Attendance attendance = attendanceRepository.findById(id)
                .orElseThrow(() ->
                        new ResponseStatusException(
                                HttpStatus.NOT_FOUND,
                                "Attendance not found: " + id));

        attendance.setCheckInTime(request.checkInTime());
        attendance.setCheckOutTime(request.checkOutTime());
        attendance.setStatus(request.status());

        return toResponse(attendanceRepository.save(attendance));
    }

    // Delete Attendance
    public void deleteAttendance(Long id) {
        Attendance attendance = attendanceRepository.findById(id)
                .orElseThrow(() ->
                        new ResponseStatusException(
                                HttpStatus.NOT_FOUND,
                                "Attendance not found: " + id));

        attendanceRepository.delete(attendance);
    }

    // Entity to Response DTO
    private AttendanceResponse toResponse(Attendance attendance) {
        return new AttendanceResponse(
                attendance.getId(),
                attendance.getEmployeeId(),
                attendance.getAttendanceDate(),
                attendance.getCheckInTime(),
                attendance.getCheckOutTime(),
                attendance.getStatus()
        );
    }
}
