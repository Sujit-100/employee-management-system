package com.ems.auth.service;

import com.ems.auth.dto.LoginRequest;
import com.ems.auth.dto.LoginResponse;
import com.ems.auth.dto.RegisterRequest;
import com.ems.auth.dto.UserAccessRequest;
import com.ems.auth.dto.UserResponse;
import com.ems.auth.entity.Role;
import com.ems.auth.entity.User;
import com.ems.auth.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
public class UserService {

    private static final Logger log =
            LoggerFactory.getLogger(UserService.class);

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final TokenService tokenService;
    private final LoginAttempts loginAttempts;

    // Compared with when the email is unknown, see login
    private final String unusedHash;

    public UserService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            TokenService tokenService,
            LoginAttempts loginAttempts) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.tokenService = tokenService;
        this.loginAttempts = loginAttempts;
        this.unusedHash = passwordEncoder.encode(UUID.randomUUID().toString());
    }

    // Everyone starts as EMPLOYEE without any records. Emails are not
    // verified, so an ADMIN has to link the employee.
    public UserResponse register(RegisterRequest request) {
        return UserResponse.from(createUser(
                request.email(), request.password(), Role.EMPLOYEE));
    }

    public User createUser(String email, String password, Role role) {

        // BCrypt cannot use more than 72 bytes
        if (password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Password is too long"
            );
        }

        return save(new User(
                        normalize(email),
                        passwordEncoder.encode(password),
                        role),
                "Email is already registered");
    }

    public LoginResponse login(LoginRequest request) {

        String email = normalize(request.email());

        // Also counted for unknown emails, to not reveal which ones exist
        if (!loginAttempts.tryStart(email)) {
            throw new ResponseStatusException(
                    HttpStatus.TOO_MANY_REQUESTS,
                    "Too many failed logins. Please try again later"
            );
        }

        User user = userRepository
                .findByEmail(email)
                .orElse(null);

        // Always check a hash, so the answer takes equally long whether
        // or not the email exists
        boolean passwordMatches = passwordEncoder.matches(
                request.password(),
                user != null ? user.getPasswordHash() : unusedHash);

        // One message for every reason, to not reveal which emails exist
        if (user == null || !passwordMatches || !user.isEnabled()) {
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "Invalid email or password"
            );
        }

        loginAttempts.succeeded(email);

        return tokenService.createToken(user);
    }

    public List<UserResponse> getAllUsers() {
        return userRepository.findAll()
                .stream()
                .map(UserResponse::from)
                .toList();
    }

    public UserResponse getUser(Long id) {
        return UserResponse.from(findUser(id));
    }

    public UserResponse changeAccess(
            Long id, UserAccessRequest request, Long currentUserId) {

        // Otherwise the last ADMIN could lock everybody out
        if (id.equals(currentUserId)) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "You cannot change your own access"
            );
        }

        User user = findUser(id);

        user.setRole(request.role());
        user.setEmployeeId(request.employeeId());
        user.setEnabled(request.enabled());

        UserResponse response = UserResponse.from(save(
                user, "Another user is already linked to this employee"));

        log.info("User {} set user {} to role={} employeeId={} enabled={}",
                currentUserId, id, response.role(),
                response.employeeId(), response.enabled());

        return response;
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

    // The database makes sure that emails and employees are unique
    private User save(User user, String duplicateMessage) {
        try {
            return userRepository.saveAndFlush(user);
        } catch (DataIntegrityViolationException ex) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, duplicateMessage, ex);
        }
    }

    private String normalize(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
