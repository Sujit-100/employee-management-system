package com.ems.auth.config;

import com.ems.auth.entity.Role;
import com.ems.auth.repository.UserRepository;
import com.ems.auth.service.UserService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

// Only an ADMIN can give roles, so the first one comes from the environment.
// Runs before the service accepts requests.
@Component
public class AdminInitializer implements InitializingBean {

    private static final Logger log =
            LoggerFactory.getLogger(AdminInitializer.class);

    private final UserRepository userRepository;
    private final UserService userService;
    private final String email;
    private final String password;

    public AdminInitializer(
            UserRepository userRepository,
            UserService userService,
            @Value("${auth.admin.email}") String email,
            @Value("${auth.admin.password}") String password) {
        this.userRepository = userRepository;
        this.userService = userService;
        this.email = email;
        this.password = password;
    }

    @Override
    public void afterPropertiesSet() {

        if (userRepository.existsByRole(Role.ADMIN)) {
            return;
        }

        if (email.isBlank() || password.isBlank()) {
            log.warn("There is no ADMIN yet. Set ADMIN_EMAIL and "
                    + "ADMIN_PASSWORD and restart.");
            return;
        }

        if (password.length() < 12) {
            throw new IllegalStateException(
                    "ADMIN_PASSWORD must have at least 12 characters");
        }

        userService.createUser(email, password, Role.ADMIN);
        log.info("Created the first ADMIN");
    }
}
