package com.startup.social.transport.objection;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;

interface StopObjectionRepository extends JpaRepository<StopObjection, Long> {

    List<StopObjection> findAllByStatusOrderByCreatedAtAsc(StopObjection.Status status);

    List<StopObjection> findAllByStatusAndLatitudeBetweenAndLongitudeBetween(StopObjection.Status status,
                                                                             double minLatitude, double maxLatitude,
                                                                             double minLongitude, double maxLongitude);

    long countByUserIdAndCreatedAtAfter(Long userId, LocalDateTime after);

    List<StopObjection> findAllByUserId(Long userId);
}
