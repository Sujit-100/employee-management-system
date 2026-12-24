package com.ems.auth.dto;

import com.ems.auth.entity.Role;
import com.ems.auth.entity.User;

public record UserResponse(
        Long id,
        String email,
        Role role,
        Long employeeId,
        boolean enabled
) {

    public static UserResponse from(User user) {
        return new UserResponse(
                user.getId(),
                user.getEmail(),
                user.getRole(),
                user.getEmployeeId(),
                user.isEnabled()
        );
    }
}
