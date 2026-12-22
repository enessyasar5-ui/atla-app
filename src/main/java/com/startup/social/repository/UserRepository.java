package com.startup.social.repository;

import com.startup.social.entity.User;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {
    Optional<User> findByEmail(String email);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.id = :id")
    Optional<User> findByIdForUpdate(@Param("id") Long id);

    @EntityGraph(attributePaths = {"memberships", "memberships.company", "driverProfile"})
    Optional<User> findDetailedByEmail(String email);

    java.util.Optional<User> findByInviteCode(String inviteCode);

    long countByReferredBy_Id(Long userId);

    long countByReferredBy_IdAndReferralRewardedTrue(Long userId);

    java.util.List<User> findAllByDeletionRequestedAtBefore(java.time.LocalDateTime cutoff);
}
