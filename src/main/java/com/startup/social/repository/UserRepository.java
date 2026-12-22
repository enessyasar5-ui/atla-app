package com.startup.social.repository;

import com.startup.social.entity.User;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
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

    /** @return 1: ödül hakkı bu çağrıda kullanıldı, 0: daha önce kullanılmıştı */
    @Modifying(flushAutomatically = true)
    @Query("update User u set u.referralRewarded = true where u.id = :id and (u.referralRewarded is null or u.referralRewarded = false)")
    int markReferralRewarded(@Param("id") Long id);

    @Modifying(flushAutomatically = true)
    @Query("update User u set u.bonusPoints = coalesce(u.bonusPoints, 0) + :points where u.id = :id")
    int addBonusPoints(@Param("id") Long id, @Param("points") int points);

    @Modifying(flushAutomatically = true)
    @Query("update User u set u.noShowCount = coalesce(u.noShowCount, 0) + 1 where u.id = :id")
    int addNoShow(@Param("id") Long id);

    long countByReferredBy_Id(Long userId);

    long countByReferredBy_IdAndReferralRewardedTrue(Long userId);

    java.util.List<User> findAllByDeletionRequestedAtBefore(java.time.LocalDateTime cutoff);
}
