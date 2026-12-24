
package com.ems.attendance.controller;

import com.ems.attendance.dto.AttendanceRequest;
import com.ems.attendance.dto.AttendanceResponse;
import com.ems.attendance.service.AttendanceService;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PostAuthorize;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/attendance")
@PreAuthorize("hasAnyRole('ADMIN', 'HR')")
public class AttendanceController {

    private final AttendanceService attendanceService;

    public AttendanceController(AttendanceService attendanceService) {
        this.attendanceService = attendanceService;
    }

    // Create Attendance
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public AttendanceResponse createAttendance(
            @Valid @RequestBody AttendanceRequest request) {
        return attendanceService.createAttendance(request);
    }

    // Get All Attendance
    @GetMapping
    public List<AttendanceResponse> getAllAttendance() {
        return attendanceService.getAllAttendance();
    }

    // Get Attendance By ID
    @GetMapping("/{id}")
    @PreAuthorize("isAuthenticated()")
    @PostAuthorize("hasAnyRole('ADMIN', 'HR') "
            + "or @currentUser.isEmployee(returnObject.employeeId())")
    public AttendanceResponse getAttendanceById(@PathVariable Long id) {
        return attendanceService.getAttendanceById(id);
    }

    // Get Attendance By Employee ID
    @GetMapping("/employee/{employeeId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'HR') "
            + "or @currentUser.isEmployee(#employeeId)")
    public List<AttendanceResponse> getAttendanceByEmployeeId(
            @PathVariable Long employeeId) {
        return attendanceService.getAttendanceByEmployeeId(employeeId);
    }

    // Get Attendance By Date
    @GetMapping("/date/{date}")
    public List<AttendanceResponse> getAttendanceByDate(
            @PathVariable LocalDate date) {
        return attendanceService.getAttendanceByDate(date);
    }

    // Update Attendance
    @PutMapping("/{id}")
    public AttendanceResponse updateAttendance(
            @PathVariable Long id,
            @Valid @RequestBody AttendanceRequest request) {
        return attendanceService.updateAttendance(id, request);
    }

    // Delete Attendance
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteAttendance(@PathVariable Long id) {
        attendanceService.deleteAttendance(id);
    }
}
