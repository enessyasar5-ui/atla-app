package com.startup.social.repository;

import com.startup.social.entity.TripSession;
import com.startup.social.entity.TripSessionStatus;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface TripSessionRepository extends JpaRepository<TripSession, Long> {

    @EntityGraph(attributePaths = {
            "routeOffer",
            "routeOffer.driver",
            "routeOffer.originStop",
            "routeOffer.destinationStop",
            "driver"
    })
    List<TripSession> findAllByStatusOrderByStartedAtDesc(TripSessionStatus status);

    @EntityGraph(attributePaths = {
            "routeOffer",
            "routeOffer.driver",
            "routeOffer.originStop",
            "routeOffer.destinationStop",
            "driver"
    })
    List<TripSession> findAllByRouteOffer_IdInAndStatus(Collection<Long> routeOfferIds, TripSessionStatus status);

    @EntityGraph(attributePaths = {
            "routeOffer",
            "routeOffer.driver",
            "routeOffer.originStop",
            "routeOffer.destinationStop",
            "driver"
    })
    Optional<TripSession> findFirstByRouteOffer_IdAndStatusOrderByStartedAtDesc(Long routeOfferId, TripSessionStatus status);

    @EntityGraph(attributePaths = {
            "routeOffer",
            "routeOffer.driver",
            "routeOffer.originStop",
            "routeOffer.destinationStop",
            "driver"
    })
    Optional<TripSession> findFirstByDriver_IdAndStatusOrderByStartedAtDesc(Long driverId, TripSessionStatus status);

    @Transactional
    void deleteAllByRouteOffer_IdIn(Collection<Long> routeOfferIds);

    List<TripSession> findAllByDriver_Id(Long driverId);
}
