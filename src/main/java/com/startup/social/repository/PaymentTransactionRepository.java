package com.startup.social.repository;

import com.startup.social.entity.PaymentTransaction;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface PaymentTransactionRepository extends JpaRepository<PaymentTransaction, Long> {
    Optional<PaymentTransaction> findByReservationId(Long reservationId);

    /** Satır kilidi: aynı ödeme için eş zamanlı gelen bildirimler (ve iptal) sırayla işlenir. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from PaymentTransaction t where t.conversationId = :conversationId")
    Optional<PaymentTransaction> findByConversationIdForUpdate(@Param("conversationId") String conversationId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from PaymentTransaction t where t.reservation.id = :reservationId")
    Optional<PaymentTransaction> findByReservationIdForUpdate(@Param("reservationId") Long reservationId);
}
