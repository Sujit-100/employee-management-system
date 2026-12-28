package com.ems.auth.service;

import com.ems.auth.dto.LoginResponse;
import com.ems.auth.entity.Session;
import com.ems.auth.entity.User;
import com.ems.auth.repository.SessionRepository;
import com.ems.auth.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.time.Instant;

// The other services cannot see that an access token was taken back, so it
// lives only a few minutes. The refresh token fetches the next one, and only
// works while the session is in the database.
@Service
public class SessionService {

    private static final Logger log =
            LoggerFactory.getLogger(SessionService.class);

    private final SessionRepository sessionRepository;
    private final UserRepository userRepository;
    private final TokenService tokenService;
    private final Duration duration;

    public SessionService(
            SessionRepository sessionRepository,
            UserRepository userRepository,
            TokenService tokenService,
            @Value("${auth.session.duration}") Duration duration) {
        this.sessionRepository = sessionRepository;
        this.userRepository = userRepository;
        this.tokenService = tokenService;
        this.duration = duration;
    }

    @Transactional
    public LoginResponse start(User user) {

        Instant now = Instant.now();
        sessionRepository.deleteExpired(now);

        String refreshToken = SecretTokens.create();
        sessionRepository.save(new Session(
                user.getId(),
                SecretTokens.hash(refreshToken),
                now.plus(duration)));

        return tokenService.createToken(user, refreshToken);
    }

    // Every refresh token works once and is replaced by a new one.
    // noRollbackFor: the deletions must stay although the answer is 401.
    @Transactional(noRollbackFor = ResponseStatusException.class)
    public LoginResponse refresh(String refreshToken) {

        String hash = SecretTokens.hash(refreshToken);
        Session session = sessionRepository.findByTokenHash(hash).orElse(null);

        if (session == null) {
            // An old token means that two people have it: log out both
            if (sessionRepository.deleteByAnyTokenHash(hash) > 0) {
                log.warn("A used refresh token came again, session ended");
            }
            throw loginAgain();
        }

        // Read again, so a new role or a disabled account counts from now on
        User user = userRepository.findById(session.getUserId()).orElse(null);

        if (user == null || !user.isEnabled()
                || !session.getExpiresAt().isAfter(Instant.now())) {
            sessionRepository.deleteByAnyTokenHash(hash);
            throw loginAgain();
        }

        String newRefreshToken = SecretTokens.create();

        if (sessionRepository.replaceToken(
                hash, SecretTokens.hash(newRefreshToken)) == 0) {
            throw loginAgain();
        }

        return tokenService.createToken(user, newRefreshToken);
    }

    // Logout
    @Transactional
    public void end(String refreshToken) {
        sessionRepository.deleteByAnyTokenHash(SecretTokens.hash(refreshToken));
    }

    // Logout on every device
    @Transactional
    public void endAll(Long userId) {
        sessionRepository.deleteByUserId(userId);
    }

    private ResponseStatusException loginAgain() {
        return new ResponseStatusException(
                HttpStatus.UNAUTHORIZED, "Please log in again");
    }
}
