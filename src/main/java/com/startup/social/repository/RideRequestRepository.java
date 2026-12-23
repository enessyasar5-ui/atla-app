package com.startup.social.repository;

import com.startup.social.entity.RideRequest;
import com.startup.social.entity.RideRequestStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface RideRequestRepository extends JpaRepository<RideRequest, Long> {

    // NOT: @EntityGraph YOK — bilerek. routeOffer'ın aynı session'da yeni kaydedildiği
    // durumda (createRouteOffer) derin graph hydration Hibernate 6.6 NPE'sine giriyor
    // (EntityInitializerImpl.resolveInstanceSubInitializers → entityEntry null). Lazy
    // bırakıp DB seviyesinde statüye göre filtreleyince bu yol tetiklenmez.
    List<RideRequest> findAllByRouteOfferIdAndStatus(Long routeOfferId, RideRequestStatus status);

    @EntityGraph(attributePaths = {
            "routeOffer",
            "routeOffer.driver",
            "routeOffer.originStop",
            "routeOffer.destinationStop",
            "routeOffer.company",
            "passenger",
            "originStop",
            "destinationStop"
    })
    List<RideRequest> findAllByRouteOfferId(Long routeOfferId);

    @EntityGraph(attributePaths = {
            "routeOffer",
            "routeOffer.driver",
            "routeOffer.originStop",
            "routeOffer.destinationStop",
            "routeOffer.company",
            "passenger",
            "originStop",
            "destinationStop"
    })
    List<RideRequest> findAllByRouteOffer_Driver_IdOrderByCreatedAtDesc(Long driverId);

    @EntityGraph(attributePaths = {
            "routeOffer",
            "routeOffer.driver",
            "routeOffer.originStop",
            "routeOffer.destinationStop",
            "routeOffer.company",
            "passenger",
            "originStop",
            "destinationStop"
    })
    List<RideRequest> findAllByPassengerIdOrderByCreatedAtDesc(Long passengerId);

    /** Her tamamlanan yolculuk için sürücünün kimliği (aynı sürücü birden çok kez döner). */
    @Query("select r.routeOffer.driver.id from RideRequest r where r.passenger.id = :passengerId "
            + "and r.status = com.startup.social.entity.RideRequestStatus.COMPLETED and r.createdAt > :since")
    List<Long> driversOfCompletedRides(@Param("passengerId") Long passengerId, @Param("since") java.time.LocalDateTime since);

    @Query("select distinct r.routeOffer.id from RideRequest r where r.passenger.id = :passengerId "
            + "and r.status = com.startup.social.entity.RideRequestStatus.APPROVED")
    List<Long> findApprovedRouteIds(@Param("passengerId") Long passengerId);

    /** Talebi yüklemeden rotasını bulur (önce rota kilitlenir, sonra talep okunur). */
    @Query("select r.routeOffer.id from RideRequest r where r.id = :id")
    Optional<Long> findRouteOfferIdById(@Param("id") Long id);

    /** WebSocket abonelik yetkisi: bu yolcunun bu rotada canli (bekleyen/onayli) talebi var mi? */
    boolean existsByRouteOffer_IdAndPassenger_EmailIgnoreCaseAndStatusIn(Long routeOfferId,
                                                                         String passengerEmail,
                                                                         java.util.Collection<RideRequestStatus> statuses);
}
