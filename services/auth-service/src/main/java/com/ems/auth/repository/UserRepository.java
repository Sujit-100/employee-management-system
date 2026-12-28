package com.ems.auth.repository;

import com.ems.auth.entity.Role;
import com.ems.auth.entity.User;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByEmail(String email);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<User> findByResetCodeHash(String resetCodeHash);

    boolean existsByRole(Role role);
}
