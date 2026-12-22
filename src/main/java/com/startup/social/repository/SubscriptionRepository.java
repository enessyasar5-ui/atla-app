package com.startup.social.repository;

import com.startup.social.entity.Subscription;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.Optional;

public interface SubscriptionRepository extends JpaRepository<Subscription, Long> {
    Optional<Subscription> findFirstByUserIdAndStatusOrderByEndDateDesc(Long userId, String status);

    java.util.List<Subscription> findAllByUser_Id(Long userId);

    @Transactional
    void deleteAllByUser_IdIn(Collection<Long> userIds);
}
