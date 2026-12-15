package com.pulso.user.verification;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface EmailVerificationRepository extends JpaRepository<EmailVerification, Long> {

    Optional<EmailVerification> findTopByEmailAndUsedFalseOrderByCreatedAtDesc(String email);

    @Modifying
    @Query("""
            UPDATE EmailVerification v
            SET v.used = true
            WHERE v.email = :email AND v.used = false
            """)
    void invalidatePendingByEmail(@Param("email") String email);
}
