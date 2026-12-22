package com.startup.social.feature.hazard;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface StopHazardReportRepository extends JpaRepository<StopHazardReport, Long> {

    List<StopHazardReport> findAllByStatusNot(StopHazardReport.Status status);

    List<StopHazardReport> findAllByStatusOrderByCreatedAtAsc(StopHazardReport.Status status);

    List<StopHazardReport> findAllByLatitudeBetweenAndLongitudeBetween(double minLat, double maxLat, double minLng, double maxLng);

    java.util.List<StopHazardReport> findAllByReporter_Id(Long userId);
}
