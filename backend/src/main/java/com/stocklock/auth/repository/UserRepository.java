package com.stocklock.auth.repository;

import com.stocklock.auth.entity.User;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@Repository
public interface UserRepository extends JpaRepository<User, Long> {
    Optional<User> findByUsername(String username);
    boolean existsByUsername(String username);
    boolean existsByEmail(String email);

    @Modifying
    @Transactional
    @Query(value = """
            UPDATE users
            SET enabled = TRUE
            WHERE (username = 'admin'
                   AND email = 'admin@stocklock.dev'
                   AND password_hash = '$2a$10$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7p92ldGxad68LJZdL17lhWy')
               OR (username = 'testuser'
                   AND email = 'user@stocklock.dev'
                   AND password_hash = '$2a$10$8KzPH.xtsBcKxrFXNjQJ0eO7SLEj5PJD2.KL0qXaI0sN9.0LVS.S6')
            """, nativeQuery = true)
    int enableDevelopmentSeedAccounts();

    @Modifying
    @Transactional
    @Query(value = """
            UPDATE users
            SET enabled = FALSE
            WHERE (username = 'admin' AND email = 'admin@stocklock.dev')
               OR (username = 'testuser' AND email = 'user@stocklock.dev')
            """, nativeQuery = true)
    int disableDevelopmentSeedAccounts();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT u FROM User u WHERE u.id = :id")
    Optional<User> findByIdForUpdate(@Param("id") Long id);
}
