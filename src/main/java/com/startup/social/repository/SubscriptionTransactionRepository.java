package com.startup.social.repository;

import com.startup.social.entity.SubscriptionTransaction;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface SubscriptionTransactionRepository extends JpaRepository<SubscriptionTransaction, Long> {
    /** Satır kilidi: aynı ödeme için eş zamanlı gelen bildirimler (ve iptal) sırayla işlenir. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from SubscriptionTransaction t where t.conversationId = :conversationId")
    Optional<SubscriptionTransaction> findByConversationIdForUpdate(@Param("conversationId") String conversationId);
}
