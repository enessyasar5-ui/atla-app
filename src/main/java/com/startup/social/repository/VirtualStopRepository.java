package com.startup.social.repository;

import com.startup.social.entity.VirtualStop;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

import java.util.Optional;

public interface VirtualStopRepository extends JpaRepository<VirtualStop, Long> {
    Optional<VirtualStop> findFirstByName(String name);

    List<VirtualStop> findAllByCreatedBy_Id(Long userId);

    Optional<VirtualStop> findFirstByCreatedBy_IdAndTemporaryStopTrueAndLatitudeBetweenAndLongitudeBetween(
            Long createdByUserId,
            Double minLatitude,
            Double maxLatitude,
            Double minLongitude,
            Double maxLongitude
    );

    /** Hicbir rota veya talebin kullanmadigi gecici duraklar (acilis temizligi bunlari silebilir). */
    @Query("select v from VirtualStop v where v.temporaryStop = true "
            + "and not exists (select 1 from RouteOffer r where r.originStop = v or r.destinationStop = v) "
            + "and not exists (select 1 from RideRequest q where q.originStop = v or q.destinationStop = v)")
    List<VirtualStop> findUnreferencedTemporaryStops();
}
