package com.example.project_management_backend.feature.auth.repository;

import com.example.project_management_backend.feature.auth.entity.PasswordResetOtp;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PasswordResetOtpRepository extends JpaRepository<PasswordResetOtp, Long> {

    long countByUserIdAndCreatedAtAfter(Long userId, Instant time);

    /** The newest OTP is the only valid one. Locked, so parallel guesses are counted one by one. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<PasswordResetOtp> findFirstByUserIdOrderByIdDesc(Long userId);

    @Modifying
    @Query("delete from PasswordResetOtp o where o.user.id = :userId and o.createdAt < :before")
    void deleteOlderThan(@Param("userId") Long userId, @Param("before") Instant before);

    @Modifying
    @Query("delete from PasswordResetOtp o where o.user.id = :userId")
    void deleteAllOfUser(@Param("userId") Long userId);
}
