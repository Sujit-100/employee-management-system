
package com.ems.attendance.service;

import com.ems.attendance.dto.AttendanceRequest;
import com.ems.attendance.dto.AttendanceResponse;
import com.ems.attendance.entity.Attendance;
import com.ems.attendance.repository.AttendanceRepository;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@Service
public class AttendanceService {

    private final AttendanceRepository attendanceRepository;

    public AttendanceService(AttendanceRepository attendanceRepository) {
        this.attendanceRepository = attendanceRepository;
    }

    // Create Attendance
    public AttendanceResponse createAttendance(AttendanceRequest request) {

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
