package com.startup.social.repository;

import com.startup.social.entity.Reservation;
import com.startup.social.entity.ReservationStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ReservationRepository extends JpaRepository<Reservation, Long> {
    long countByEvent_IdAndStatusIn(Long eventId, Collection<ReservationStatus> statuses);

    boolean existsByEvent_IdAndUser_IdAndStatusIn(Long eventId, Long userId, Collection<ReservationStatus> statuses);

    @EntityGraph(attributePaths = {"user", "event", "event.venue", "event.company"})
    List<Reservation> findAllByUserIdOrderByCreatedAtDesc(Long userId);

    @EntityGraph(attributePaths = {"user", "event", "event.venue", "event.company"})
    Optional<Reservation> findByIdAndUserId(Long id, Long userId);

    /** Satır kilidi: ödeme bildirimi ile iptal aynı anda gelirse biri diğerinin yazdığını ezmesin. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from Reservation r where r.id = :id")
    Optional<Reservation> findByIdForUpdate(@Param("id") Long id);
}




