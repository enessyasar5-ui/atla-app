package com.startup.social.transport.objection;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;

interface StopObjectionRepository extends JpaRepository<StopObjection, Long> {

    long countByUser_IdAndCreatedAtAfter(Long userId, LocalDateTime since);

    List<StopObjection> findAllByStatusOrderByCreatedAtAscIdAsc(StopObjection.Status status);

    List<StopObjection> findAllByStatusAndLatitudeBetweenAndLongitudeBetween(
            StopObjection.Status status, double minLatitude, double maxLatitude, double minLongitude, double maxLongitude);

    List<StopObjection> findAllByUser_Id(Long userId);
}
