package com.startup.social.feature.rating;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface TripRatingRepository extends JpaRepository<TripRating, Long> {

    boolean existsByRideRequest_IdAndRater_Id(Long rideRequestId, Long raterId);

    @Query("select avg(r.score) from TripRating r where r.ratee.id = :userId")
    Double averageScore(@Param("userId") Long userId);

    long countByRatee_Id(Long userId);

    List<TripRating> findTop20ByRatee_IdOrderByCreatedAtDesc(Long userId);

    List<TripRating> findAllByRater_Id(Long userId);
}
