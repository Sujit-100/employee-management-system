
package com.ems.attendance.dto;

import com.ems.attendance.entity.AttendanceStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.time.LocalDate;
import java.time.LocalTime;

public record AttendanceRequest(

        @NotNull
        @Positive
        Long employeeId,

        @NotNull
        LocalDate attendanceDate,

        LocalTime checkInTime,

        LocalTime checkOutTime,

        @NotNull
        AttendanceStatus status

) {}
