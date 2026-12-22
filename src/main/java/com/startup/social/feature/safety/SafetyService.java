package com.startup.social.feature.safety;

import com.startup.social.driver.Drivers;
import com.startup.social.config.FeatureFlags;
import com.startup.social.entity.DriverProfile;
import com.startup.social.entity.RideRequest;
import com.startup.social.entity.RideRequestStatus;
import com.startup.social.entity.TripSession;
import com.startup.social.entity.TripSessionStatus;
import com.startup.social.entity.User;
import com.startup.social.entity.VehicleProfile;
import com.startup.social.exception.BadRequestException;
import com.startup.social.exception.ForbiddenException;
import com.startup.social.exception.NotFoundException;
import com.startup.social.repository.RideRequestRepository;
import com.startup.social.repository.TripSessionRepository;
import com.startup.social.repository.UserRepository;
import com.startup.social.service.LiveLocationStore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.EnumSet;
import java.util.Optional;

/**
 * Yolculuk güvenliği (özellik: trip-safety):
 * <ul>
 *   <li>Paylaşım linki: yolcu (ya da sürücü) yolculuğu bir yakınıyla paylaşır. Link sürücü adı, plaka,
 *       araç ve canlı konumu gösterir; yolculuk bitince ya da 6 saat sonra kapanır.</li>
 *   <li>Acil durum: telefon 112'yi arar (ön yüz), aynı anda acil durum kişisine SMS ile izleme linki gider,
 *       olay log'a yazılır.</li>
 * </ul>
 */
@Service
public class SafetyService {

    static final String FEATURE = "trip-safety";
    private static final Logger LOGGER = LoggerFactory.getLogger(SafetyService.class);
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final int LINK_HOURS = 6;

    public record ShareLinkView(String token, String url, LocalDateTime expiresAt) {
    }

    public record PublicTripView(String driverFirstName, String vehicle, String plate, String color,
                                 String status, Double latitude, Double longitude, LocalDateTime locationAt,
                                 Double pickupLatitude, Double pickupLongitude, String pickupName,
                                 Double dropoffLatitude, Double dropoffLongitude, String dropoffName,
                                 boolean emergency, LocalDateTime expiresAt) {
    }

    public record EmergencyContact(String name, String phone) {
    }

    public record EmergencyResult(String shareUrl, boolean smsSent, String contactName) {
    }

    private final TripShareLinkRepository linkRepository;
    private final RideRequestRepository rideRequestRepository;
    private final TripSessionRepository tripSessionRepository;
    private final Drivers drivers;
    private final UserRepository userRepository;
    private final LiveLocationStore liveLocationStore;
    private final SmsSender smsSender;
    private final FeatureFlags featureFlags;
    private final String publicBaseUrl;

    public SafetyService(TripShareLinkRepository linkRepository,
                         RideRequestRepository rideRequestRepository,
                         TripSessionRepository tripSessionRepository,
                         Drivers drivers,
                         UserRepository userRepository,
                         LiveLocationStore liveLocationStore,
                         SmsSender smsSender,
                         FeatureFlags featureFlags,
                         @Value("${app.public-base-url:http://localhost:5173}") String publicBaseUrl) {
        this.linkRepository = linkRepository;
        this.rideRequestRepository = rideRequestRepository;
        this.tripSessionRepository = tripSessionRepository;
        this.drivers = drivers;
        this.userRepository = userRepository;
        this.liveLocationStore = liveLocationStore;
        this.smsSender = smsSender;
        this.featureFlags = featureFlags;
        this.publicBaseUrl = publicBaseUrl.replaceAll("/+$", "");
    }

    @Transactional
    public ShareLinkView createShareLink(User user, Long rideRequestId) {
        featureFlags.require(FEATURE);
        return toView(newLink(user, loadParticipating(user, rideRequestId), false));
    }

    @Transactional(readOnly = true)
    public PublicTripView publicView(String token) {
        featureFlags.require(FEATURE);
        TripShareLink link = linkRepository.findByToken(token == null ? "" : token)
                .filter(found -> found.getExpiresAt().isAfter(LocalDateTime.now()))
                .orElseThrow(() -> new NotFoundException("LINK_EXPIRED", "Bu izleme linki süresi dolmuş ya da geçersiz"));
        RideRequest rideRequest = link.getRideRequest();
        if (!EnumSet.of(RideRequestStatus.APPROVED, RideRequestStatus.PENDING).contains(rideRequest.getStatus())) {
            throw new NotFoundException("LINK_EXPIRED", "Yolculuk tamamlandı; izleme kapandı");
        }
        User driver = rideRequest.getRouteOffer().getDriver();
        VehicleProfile vehicle = drivers.profile(driver.getId())
                .map(DriverProfile::getVehicleProfile).orElse(null);
        Optional<LiveLocationStore.LiveLocation> location = activeTrip(rideRequest)
                .flatMap(trip -> liveLocationStore.latest(trip.getId()));
        return new PublicTripView(
                firstName(driver.getFullName()),
                vehicle == null ? null : vehicle.getBrandModel(),
                vehicle == null ? null : vehicle.getPlateNumber(),
                vehicle == null ? null : vehicle.getColor(),
                rideRequest.getPassengerBoardedAt() != null ? "ON_BOARD" : rideRequest.getStatus().name(),
                location.map(LiveLocationStore.LiveLocation::latitude).orElse(null),
                location.map(LiveLocationStore.LiveLocation::longitude).orElse(null),
                location.map(found -> LocalDateTime.ofInstant(found.at(), java.time.ZoneId.systemDefault())).orElse(null),
                rideRequest.getOriginStop() == null ? null : rideRequest.getOriginStop().getLatitude(),
                rideRequest.getOriginStop() == null ? null : rideRequest.getOriginStop().getLongitude(),
                rideRequest.getOriginStop() == null ? null : rideRequest.getOriginStop().getName(),
                rideRequest.getDestinationStop() == null ? null : rideRequest.getDestinationStop().getLatitude(),
                rideRequest.getDestinationStop() == null ? null : rideRequest.getDestinationStop().getLongitude(),
                rideRequest.getDestinationStop() == null ? null : rideRequest.getDestinationStop().getName(),
                link.isEmergency(),
                link.getExpiresAt());
    }

    @Transactional
    public EmergencyResult emergency(User user, Long rideRequestId, Double latitude, Double longitude) {
        featureFlags.require(FEATURE);
        LOGGER.error("EMERGENCY pressed by user {} (rideRequest={}, at={},{})", user.getId(), rideRequestId, latitude, longitude);
        String url = null;
        String plate = null;
        if (rideRequestId != null) {
            RideRequest rideRequest = loadParticipating(user, rideRequestId);
            url = toView(newLink(user, rideRequest, true)).url();
            plate = drivers.profile(rideRequest.getRouteOffer().getDriver().getId())
                    .map(DriverProfile::getVehicleProfile).map(VehicleProfile::getPlateNumber).orElse(null);
        }
        boolean smsSent = false;
        if (user.getEmergencyContactPhone() != null && !user.getEmergencyContactPhone().isBlank()) {
            StringBuilder message = new StringBuilder()
                    .append(firstName(user.getFullName())).append(" Atla! uygulamasında acil durum butonuna bastı.");
            if (plate != null) {
                message.append(" Araç plakası: ").append(plate).append('.');
            }
            if (url != null) {
                message.append(" Canlı konum: ").append(url);
            } else if (latitude != null && longitude != null) {
                message.append(" Konum: https://maps.google.com/?q=").append(latitude).append(',').append(longitude);
            }
            smsSent = smsSender.send(user.getEmergencyContactPhone(), message.toString());
        }
        return new EmergencyResult(url, smsSent, user.getEmergencyContactName());
    }

    @Transactional(readOnly = true)
    public EmergencyContact emergencyContact(User user) {
        return new EmergencyContact(user.getEmergencyContactName(), user.getEmergencyContactPhone());
    }

    @Transactional
    public EmergencyContact updateEmergencyContact(User user, EmergencyContact contact) {
        String phone = contact == null || contact.phone() == null ? null : contact.phone().replaceAll("[^0-9+]", "");
        if (phone != null && !phone.isBlank() && (phone.length() < 10 || phone.length() > 15)) {
            throw new BadRequestException("INVALID_PHONE", "Telefon numarası geçersiz");
        }
        user.setEmergencyContactName(contact == null || contact.name() == null || contact.name().isBlank()
                ? null : contact.name().trim().substring(0, Math.min(120, contact.name().trim().length())));
        user.setEmergencyContactPhone(phone == null || phone.isBlank() ? null : phone);
        userRepository.save(user);
        return emergencyContact(user);
    }

    private RideRequest loadParticipating(User user, Long rideRequestId) {
        RideRequest rideRequest = rideRequestRepository.findById(rideRequestId)
                .orElseThrow(() -> new NotFoundException("Ride request not found"));
        boolean participant = rideRequest.getPassenger().getId().equals(user.getId())
                || rideRequest.getRouteOffer().getDriver().getId().equals(user.getId());
        if (!participant) {
            throw new ForbiddenException("Bu yolculukta yer almıyorsun");
        }
        return rideRequest;
    }

    private TripShareLink newLink(User user, RideRequest rideRequest, boolean emergency) {
        byte[] bytes = new byte[24];
        RANDOM.nextBytes(bytes);
        TripShareLink link = new TripShareLink();
        link.setToken(Base64.getUrlEncoder().withoutPadding().encodeToString(bytes));
        link.setRideRequest(rideRequest);
        link.setCreatedBy(user);
        link.setCreatedAt(LocalDateTime.now());
        link.setExpiresAt(LocalDateTime.now().plusHours(LINK_HOURS));
        link.setEmergency(emergency);
        return linkRepository.save(link);
    }

    private Optional<TripSession> activeTrip(RideRequest rideRequest) {
        return tripSessionRepository.findFirstByRouteOffer_IdAndStatusOrderByStartedAtDesc(
                rideRequest.getRouteOffer().getId(), TripSessionStatus.STARTED);
    }

    private ShareLinkView toView(TripShareLink link) {
        return new ShareLinkView(link.getToken(), publicBaseUrl + "/izle/" + link.getToken(), link.getExpiresAt());
    }

    /** İzleme sayfasında sürücünün yalnızca ilk adı görünür (gizlilik). */
    private static String firstName(String fullName) {
        if (fullName == null || fullName.isBlank()) {
            return null;
        }
        return fullName.trim().split("\\s+")[0];
    }
}
