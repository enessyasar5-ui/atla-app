package com.startup.social.feature.privacy;

import com.startup.social.notice.Notices;
import com.startup.social.company.Companies;
import com.startup.social.entity.User;
import com.startup.social.feature.safety.TripShareLinkRepository;
import com.startup.social.repository.ReservationRepository;
import com.startup.social.repository.RideRequestRepository;
import com.startup.social.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * KVKK tarafı (özellik: privacy):
 * <ul>
 *   <li>Rıza kaydı: kayıtta kullanım koşulları + aydınlatma metni sürümü ve tarihi, konum rızası.</li>
 *   <li>Verimi indir: kullanıcının kendi verileri JSON olarak.</li>
 *   <li>Hesap silme: istekten {@value #DELETION_GRACE_DAYS} gün sonra anonimleştirme (o süre içinde geri alınabilir).</li>
 *   <li>Saklama: {@value #SHARE_LINK_RETENTION_DAYS} günden eski izleme linkleri silinir.</li>
 * </ul>
 */
@Service
public class PrivacyService {

    public static final String LEGAL_VERSION = "2026-11-30-taslak";
    static final int DELETION_GRACE_DAYS = 30;
    static final int SHARE_LINK_RETENTION_DAYS = 7;
    private static final Logger LOGGER = LoggerFactory.getLogger(PrivacyService.class);

    private final UserRepository userRepository;
    private final RideRequestRepository rideRequestRepository;
    private final ReservationRepository reservationRepository;
    private final TripShareLinkRepository shareLinkRepository;
    private final PasswordEncoder passwordEncoder;
    private final Companies companies;
    private final Notices notices;

    public PrivacyService(UserRepository userRepository,
                         RideRequestRepository rideRequestRepository,
                         ReservationRepository reservationRepository,
                         TripShareLinkRepository shareLinkRepository,
                         PasswordEncoder passwordEncoder,
                         Companies companies,
                         Notices notices) {
        this.userRepository = userRepository;
        this.rideRequestRepository = rideRequestRepository;
        this.reservationRepository = reservationRepository;
        this.shareLinkRepository = shareLinkRepository;
        this.passwordEncoder = passwordEncoder;
        this.companies = companies;
        this.notices = notices;
    }

    /** Kayıt anında rızaları yazar. */
    @Transactional
    public void recordConsent(User user, boolean locationConsent) {
        user.setTermsAcceptedVersion(LEGAL_VERSION);
        user.setTermsAcceptedAt(LocalDateTime.now());
        user.setLocationConsentAt(locationConsent ? LocalDateTime.now() : null);
        userRepository.save(user);
    }

    @Transactional
    public Map<String, Object> updateLocationConsent(User user, boolean consent) {
        user.setLocationConsentAt(consent ? LocalDateTime.now() : null);
        userRepository.save(user);
        return status(user);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> status(User user) {
        Map<String, Object> status = new LinkedHashMap<>();
        status.put("legalVersion", LEGAL_VERSION);
        status.put("termsAcceptedVersion", user.getTermsAcceptedVersion());
        status.put("termsAcceptedAt", user.getTermsAcceptedAt());
        status.put("locationConsent", user.getLocationConsentAt() != null);
        status.put("deletionRequestedAt", user.getDeletionRequestedAt());
        status.put("deletionScheduledFor", user.getDeletionRequestedAt() == null ? null
                : user.getDeletionRequestedAt().plusDays(DELETION_GRACE_DAYS));
        return status;
    }

    /** Kullanıcının kendi verileri (KVKK m.11). Şifre ve başkalarının kişisel verisi dahil edilmez. */
    @Transactional(readOnly = true)
    public Map<String, Object> export(User user) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("exportedAt", LocalDateTime.now());
        Map<String, Object> profile = new LinkedHashMap<>();
        profile.put("fullName", user.getFullName());
        profile.put("email", user.getEmail());
        profile.put("phone", user.getPhone());
        profile.put("homeAddress", user.getHomeAddress());
        profile.put("workAddress", user.getWorkAddress());
        profile.put("emergencyContactName", user.getEmergencyContactName());
        profile.put("emergencyContactPhone", user.getEmergencyContactPhone());
        profile.put("inviteCode", user.getInviteCode());
        profile.put("bonusPoints", user.getBonusPoints());
        profile.put("noShowCount", user.getNoShowCount());
        data.put("profile", profile);
        data.put("consents", status(user));
        data.put("rideRequests", rideRequestRepository.findAllByPassengerIdOrderByCreatedAtDesc(user.getId()).stream()
                .map(request -> {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("id", request.getId());
                    row.put("status", request.getStatus().name());
                    row.put("createdAt", request.getCreatedAt());
                    row.put("pickup", request.getOriginStop() == null ? null : request.getOriginStop().getName());
                    row.put("dropoff", request.getDestinationStop() == null ? null : request.getDestinationStop().getName());
                    row.put("boardedAt", request.getPassengerBoardedAt());
                    return row;
                }).toList());
        data.put("reservations", reservationRepository.findAllByUserIdOrderByCreatedAtDesc(user.getId()).stream()
                .map(reservation -> {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("id", reservation.getId());
                    row.put("event", reservation.getEvent() == null ? null : reservation.getEvent().getTitle());
                    row.put("status", reservation.getStatus().name());
                    row.put("amount", reservation.getAmountToPay());
                    row.put("createdAt", reservation.getCreatedAt());
                    return row;
                }).toList());
        return data;
    }

    @Transactional
    public Map<String, Object> requestDeletion(User user) {
        if (user.getDeletionRequestedAt() == null) {
            user.setDeletionRequestedAt(LocalDateTime.now());
            userRepository.save(user);
        }
        return status(user);
    }

    @Transactional
    public Map<String, Object> cancelDeletion(User user) {
        user.setDeletionRequestedAt(null);
        userRepository.save(user);
        return status(user);
    }

    /** Her gece 03:15: süresi dolan silme isteklerini anonimleştir, eski izleme linklerini sil. */
    @Scheduled(cron = "0 15 3 * * *", zone = "Europe/Istanbul")
    @Transactional
    public void nightlyCleanup() {
        LocalDateTime deletionCutoff = LocalDateTime.now().minusDays(DELETION_GRACE_DAYS);
        List<User> due = userRepository.findAllByDeletionRequestedAtBefore(deletionCutoff);
        due.forEach(this::anonymize);
        long links = shareLinkRepository.deleteByCreatedAtBefore(LocalDateTime.now().minusDays(SHARE_LINK_RETENTION_DAYS));
        if (!due.isEmpty() || links > 0) {
            LOGGER.info("Privacy cleanup: {} accounts anonymized, {} share links deleted", due.size(), links);
        }
    }

    /** Kişisel alanları siler; yolculuk/ödeme kayıtları istatistik ve yasal saklama için anonim kalır. */
    void anonymize(User user) {
        user.setFullName("Silinmiş kullanıcı");
        user.setEmail("silindi-" + user.getId() + "@atla.invalid");
        user.setPhone("-");
        user.setPassword(passwordEncoder.encode(UUID.randomUUID().toString()));
        user.setHomeAddress(null);
        user.setHomePlaceId(null);
        user.setHomeLatitude(null);
        user.setHomeLongitude(null);
        user.setHomeSnappedLatitude(null);
        user.setHomeSnappedLongitude(null);
        user.setWorkAddress(null);
        user.setWorkPlaceId(null);
        user.setWorkLatitude(null);
        user.setWorkLongitude(null);
        user.setWorkSnappedLatitude(null);
        user.setWorkSnappedLongitude(null);
        user.setEmergencyContactName(null);
        user.setEmergencyContactPhone(null);
        user.setInviteCode(null);
        user.setLocationConsentAt(null);
        user.setDeletionRequestedAt(null);
        user.setAnonymizedAt(LocalDateTime.now());
        userRepository.save(user);
        companies.forget(user.getId());
        notices.forget(user.getId());
    }
}
