package com.ems.auth.repository;

import com.ems.auth.entity.Session;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.Optional;

public interface SessionRepository extends JpaRepository<Session, Long> {

    Optional<Session> findByTokenHash(String tokenHash);

    // Returns 0 if somebody else was faster, so a token works only once
    @Modifying
    @Query("""
            update Session s
            set s.tokenHash = :newHash, s.previousTokenHash = :oldHash
            where s.tokenHash = :oldHash
            """)
    int replaceToken(String oldHash, String newHash);

    @Modifying
    @Query("delete from Session s where s.tokenHash = :hash "
            + "or s.previousTokenHash = :hash")
    int deleteByAnyTokenHash(String hash);

    @Modifying
    @Query("delete from Session s where s.userId = :userId")
    int deleteByUserId(Long userId);

    @Modifying
    @Query("delete from Session s where s.expiresAt < :now")
    int deleteExpired(Instant now);
}
