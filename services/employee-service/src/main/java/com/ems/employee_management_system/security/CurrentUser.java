package com.ems.employee_management_system.security;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

// Used in the rules of the controllers as @currentUser
@Component
public class CurrentUser {

    // True if the records of this employee belong to the logged-in user.
    // The ID comes from the signed token, so it cannot be changed.
    public boolean isEmployee(Long employeeId) {

        Authentication authentication =
                SecurityContextHolder.getContext().getAuthentication();

        return employeeId != null
                && authentication != null
                && authentication.getPrincipal() instanceof Jwt token
                && token.getClaim("employee_id") instanceof Number ownId
                && ownId.longValue() == employeeId;
    }
}
