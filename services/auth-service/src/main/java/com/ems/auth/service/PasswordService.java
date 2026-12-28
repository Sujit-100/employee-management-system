package com.ems.auth.service;

import com.ems.auth.dto.PasswordChangeRequest;
import com.ems.auth.dto.PasswordResetRequest;
import com.ems.auth.dto.ResetCodeResponse;
import com.ems.auth.entity.User;
import com.ems.auth.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;

// A new password ends all sessions, so a thief is logged out as well
@Service
public class PasswordService {

    private static final Logger log =
            LoggerFactory.getLogger(PasswordService.class);

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final SessionService sessionService;
    private final LoginAttempts loginAttempts;
    private final Duration resetCodeDuration;

    public PasswordService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            SessionService sessionService,
            LoginAttempts loginAttempts,
            @Value("${auth.reset-code.duration}") Duration resetCodeDuration) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.sessionService = sessionService;
        this.loginAttempts = loginAttempts;
        this.resetCodeDuration = resetCodeDuration;
    }

    public String hash(String password) {

        // BCrypt cannot use more than 72 bytes
        if (password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Password is too long"
            );
        }

        return passwordEncoder.encode(password);
    }

    @Transactional
    public void change(Long userId, PasswordChangeRequest request) {

        User user = findUser(userId);

        // The same limit as for logins, in case the token was stolen
        if (!loginAttempts.tryStart(user.getEmail())) {
            throw new ResponseStatusException(
                    HttpStatus.TOO_MANY_REQUESTS,
                    "Too many wrong passwords. Please try again later"
            );
        }

        if (!passwordEncoder.matches(
                request.currentPassword(), user.getPasswordHash())) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Current password is wrong"
            );
        }

        setPassword(user, request.newPassword());
        log.info("User {} changed the password", userId);
    }

    // There is no email delivery and emails are not verified, so an ADMIN
    // hands over the code after making sure who is asking
    @Transactional
    public ResetCodeResponse createResetCode(Long id, Long currentUserId) {

        if (id.equals(currentUserId)) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Change your own password instead"
            );
        }

        User user = findUser(id);
        String code = SecretTokens.create();

        user.setResetCodeHash(SecretTokens.hash(code));
        user.setResetCodeExpiresAt(Instant.now().plus(resetCodeDuration));

        log.info("User {} created a reset code for user {}",
                currentUserId, id);

        return new ResetCodeResponse(code, resetCodeDuration.toSeconds());
    }

    @Transactional
    public void reset(PasswordResetRequest request) {

        // Locked until the end, so a code cannot be used twice at once
        User user = userRepository
                .findByResetCodeHash(SecretTokens.hash(request.resetCode()))
                .filter(found -> found.getResetCodeExpiresAt()
                        .isAfter(Instant.now()))
                .orElseThrow(() ->
                        new ResponseStatusException(
                                HttpStatus.BAD_REQUEST,
                                "Reset code is invalid or expired"
                        )
                );

        setPassword(user, request.newPassword());
        log.info("User {} reset the password", user.getId());
    }

    private void setPassword(User user, String password) {
        user.setPasswordHash(hash(password));
        user.setResetCodeHash(null);
        user.setResetCodeExpiresAt(null);
        userRepository.saveAndFlush(user);
        sessionService.endAll(user.getId());
        loginAttempts.succeeded(user.getEmail());
    }

    private User findUser(Long id) {
        return userRepository.findById(id)
                .orElseThrow(() ->
                        new ResponseStatusException(
                                HttpStatus.NOT_FOUND,
                                "User not found with id: " + id
                        )
                );
    }
}
