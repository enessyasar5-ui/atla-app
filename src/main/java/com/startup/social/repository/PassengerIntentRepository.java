package com.startup.social.repository;

import com.startup.social.entity.ContextType;
import com.startup.social.entity.PassengerIntent;
import com.startup.social.entity.PassengerIntentStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface PassengerIntentRepository extends JpaRepository<PassengerIntent, Long> {

    @EntityGraph(attributePaths = {"passenger"})
    List<PassengerIntent> findAllByStatusAndContextAndExpiresAtAfter(
            PassengerIntentStatus status, ContextType context, LocalDateTime now);

    /** Satır kilidi: bekleyen yolcuyu aynı anda iki sürücü alamaz. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from PassengerIntent i where i.id = :id")
    Optional<PassengerIntent> findByIdForUpdate(@Param("id") Long id);

    List<PassengerIntent> findAllByPassenger_IdAndStatusIn(Long passengerId, Collection<PassengerIntentStatus> statuses);

    List<PassengerIntent> findAllByPassenger_Id(Long passengerId);
}
