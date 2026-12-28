package com.ems.auth.controller;

import com.ems.auth.dto.LoginRequest;
import com.ems.auth.dto.LoginResponse;
import com.ems.auth.dto.PasswordChangeRequest;
import com.ems.auth.dto.PasswordResetRequest;
import com.ems.auth.dto.RefreshRequest;
import com.ems.auth.dto.RegisterRequest;
import com.ems.auth.dto.UserResponse;
import com.ems.auth.service.PasswordService;
import com.ems.auth.service.SessionService;
import com.ems.auth.service.UserService;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final UserService userService;
    private final SessionService sessionService;
    private final PasswordService passwordService;
    private final JWKSet publicKeys;

    public AuthController(
            UserService userService,
            SessionService sessionService,
            PasswordService passwordService,
            RSAKey signingKey) {
        this.userService = userService;
        this.sessionService = sessionService;
        this.passwordService = passwordService;
        this.publicKeys = new JWKSet(signingKey.toPublicJWK());
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public UserResponse register(@Valid @RequestBody RegisterRequest request) {
        return userService.register(request);
    }

    @PostMapping("/login")
    public LoginResponse login(@Valid @RequestBody LoginRequest request) {
        return userService.login(request);
    }

    // A new access token. The refresh token is replaced as well.
    @PostMapping("/refresh")
    public LoginResponse refresh(@Valid @RequestBody RefreshRequest request) {
        return sessionService.refresh(request.refreshToken());
    }

    // Open, so it also works when the access token has expired
    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(@Valid @RequestBody RefreshRequest request) {
        sessionService.end(request.refreshToken());
    }

    @PostMapping("/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void changePassword(
            @Valid @RequestBody PasswordChangeRequest request,
            @AuthenticationPrincipal Jwt token) {
        passwordService.change(Long.valueOf(token.getSubject()), request);
    }

    // With the code from an ADMIN
    @PostMapping("/password-reset")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void resetPassword(
            @Valid @RequestBody PasswordResetRequest request) {
        passwordService.reset(request);
    }

    // The account of the current user
    @GetMapping("/me")
    public UserResponse me(@AuthenticationPrincipal Jwt token) {
        return userService.getUser(Long.valueOf(token.getSubject()));
    }

    // The other services fetch the public key here to check tokens
    @GetMapping("/jwks")
    public Map<String, Object> jwks() {
        return publicKeys.toJSONObject();
    }
}
