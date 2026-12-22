package com.startup.social.repository;

import org.springframework.data.repository.query.Param;

import org.springframework.data.jpa.repository.Query;

import org.springframework.data.jpa.repository.Lock;

import jakarta.persistence.LockModeType;

import com.startup.social.entity.RouteOffer;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface RouteOfferRepository extends JpaRepository<RouteOffer, Long> {
    List<RouteOffer> findAllByOrderByDepartureTimeAsc();

    List<RouteOffer> findAllByDriver_Id(Long driverId);

    boolean existsByContextAndOriginStop_IdAndDestinationStop_Id(com.startup.social.entity.ContextType context,
                                                                 Long originStopId,
                                                                 Long destinationStopId);

    Optional<RouteOffer> findFirstByDriver_IdAndContextAndOriginStop_IdAndDestinationStop_IdOrderByDepartureTimeDesc(
            Long driverId,
            com.startup.social.entity.ContextType context,
            Long originStopId,
            Long destinationStopId
    );

    /** Koltuk kontrolu icin satir kilidi: ayni rotaya es zamanli talepler sirayla islenir. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from RouteOffer r where r.id = :id")
    Optional<RouteOffer> findByIdForUpdate(@Param("id") Long id);
}
