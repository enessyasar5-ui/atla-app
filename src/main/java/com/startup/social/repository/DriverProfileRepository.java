package com.startup.social.repository;

import com.startup.social.entity.DriverApplicationStatus;
import com.startup.social.entity.DriverProfile;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.EntityGraph;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface DriverProfileRepository extends JpaRepository<DriverProfile, Long> {
    @EntityGraph(attributePaths = "vehicleProfile")
    Optional<DriverProfile> findByUserId(Long userId);

    @EntityGraph(attributePaths = {"user", "vehicleProfile"})
    List<DriverProfile> findAllByStatusOrderByUpdatedAtAsc(DriverApplicationStatus status);

    List<DriverProfile> findAllByUser_IdIn(Collection<Long> userIds);

    /** WebSocket abonelik yetkisi: bu sürücü profili bu kullaniciya mi ait? */
    boolean existsByIdAndUser_EmailIgnoreCase(Long id, String email);
}
