package com.startup.social.repository;

import com.startup.social.entity.Reservation;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ReservationRepository extends JpaRepository<Reservation, Long> {
    @EntityGraph(attributePaths = {"user", "event", "event.venue", "event.company"})
    List<Reservation> findAllByEventId(Long eventId);

    @EntityGraph(attributePaths = {"user", "event", "event.venue", "event.company"})
    List<Reservation> findAllByUserIdOrderByCreatedAtDesc(Long userId);

    @EntityGraph(attributePaths = {"user", "event", "event.venue", "event.company"})
    Optional<Reservation> findByIdAndUserId(Long id, Long userId);

    /** Satır kilidi: ödeme bildirimi ile iptal aynı anda gelirse biri diğerinin yazdığını ezmesin. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from Reservation r where r.id = :id")
    Optional<Reservation> findByIdForUpdate(@Param("id") Long id);
}




