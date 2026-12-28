package com.ems.auth.controller;

import com.ems.auth.dto.ResetCodeResponse;
import com.ems.auth.dto.UserAccessRequest;
import com.ems.auth.dto.UserResponse;
import com.ems.auth.service.PasswordService;
import com.ems.auth.service.UserService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/auth/users")
@PreAuthorize("hasRole('ADMIN')")
public class UserController {

    private final UserService userService;
    private final PasswordService passwordService;

    public UserController(
            UserService userService,
            PasswordService passwordService) {
        this.userService = userService;
        this.passwordService = passwordService;
    }

    @GetMapping
    public List<UserResponse> getAllUsers() {
        return userService.getAllUsers();
    }

    // Set the role, link the employee or disable the account
    @PutMapping("/{id}/access")
    public UserResponse changeAccess(
            @PathVariable Long id,
            @Valid @RequestBody UserAccessRequest request,
            @AuthenticationPrincipal Jwt token) {
        return userService.changeAccess(
                id, request, Long.valueOf(token.getSubject()));
    }

    // One-time code for a user who forgot the password
    @PostMapping("/{id}/password-reset")
    public ResetCodeResponse createResetCode(
            @PathVariable Long id,
            @AuthenticationPrincipal Jwt token) {
        return passwordService.createResetCode(
                id, Long.valueOf(token.getSubject()));
    }
}
