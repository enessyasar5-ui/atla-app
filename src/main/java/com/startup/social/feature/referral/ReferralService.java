package com.startup.social.feature.referral;

import com.startup.social.account.Accounts;
import com.startup.social.account.SignUpStep;
import com.startup.social.dto.AuthRegisterRequestDTO;
import com.startup.social.config.FeatureFlags;
import com.startup.social.entity.RideRequest;
import com.startup.social.entity.User;
import com.startup.social.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.util.Locale;
import java.util.Optional;

/**
 * Davet et, kazan (özellik: referral).
 * Her kullanıcının 8 karakterlik davet kodu var. Kodla kayıt olan kişi İLK gerçek yolculuğunu tamamlayınca
 * (yolcu binişi onaylı + sürücü tamamladı) iki taraf da {@value #REWARD_POINTS} Atla Puan kazanır. Sahte hesapla
 * puan toplamayı zorlaştırmak için ödül kayıtta değil, gerçek yolculukta verilir.
 */
@Service
public class ReferralService implements SignUpStep {

    static final String FEATURE = "referral";
    static final int REWARD_POINTS = 50;
    private static final String ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789"; // karışan harfler yok (0/O, 1/I/L)
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Logger LOGGER = LoggerFactory.getLogger(ReferralService.class);

    public record ReferralSummary(String code, String link, long invitedCount, long rewardedCount, int rewardPoints) {
    }

    private final Accounts accounts;
    private final UserRepository userRepository;
    private final FeatureFlags featureFlags;
    private final String publicBaseUrl;

    public ReferralService(Accounts accounts,
                           UserRepository userRepository,
                           FeatureFlags featureFlags,
                           @Value("${app.public-base-url:http://localhost:5173}") String publicBaseUrl) {
        this.accounts = accounts;
        this.userRepository = userRepository;
        this.featureFlags = featureFlags;
        this.publicBaseUrl = publicBaseUrl.replaceAll("/+$", "");
    }

    @Transactional
    public ReferralSummary summary(User user) {
        featureFlags.require(FEATURE);
        String code = ensureCode(accounts.lock(user.getId()));
        return new ReferralSummary(code, publicBaseUrl + "/auth?davet=" + code,
                userRepository.countByReferredBy_Id(user.getId()),
                userRepository.countByReferredBy_IdAndReferralRewardedTrue(user.getId()),
                REWARD_POINTS);
    }

    /** Geçerli kod varsa yeni kullanıcıyı davet edene bağlar; yanlış kod kaydı durdurmaz. */
    @Override
    public void signedUp(User newUser, AuthRegisterRequestDTO request) {
        String inviteCode = request.getInviteCode();
        if (!featureFlags.isEnabled(FEATURE) || inviteCode == null || inviteCode.isBlank()) {
            return;
        }
        userRepository.findByInviteCode(inviteCode.trim().toUpperCase(Locale.ROOT)).ifPresent(newUser::setReferredBy);
    }

    /** Yolculuk tamamlanınca çağrılır: davetlinin ilk gerçek yolculuğuysa iki tarafa ödül. */
    @Transactional
    public void onRideCompleted(RideRequest rideRequest) {
        if (!featureFlags.isEnabled(FEATURE) || rideRequest.getPassengerBoardedAt() == null) {
            return;
        }
        User passenger = rideRequest.getPassenger();
        User inviter = passenger.getReferredBy();
        if (inviter == null || Boolean.TRUE.equals(passenger.getReferralRewarded())) {
            return;
        }
        // Toplama veritabanında yapılır: aynı kişinin davetlileri aynı anda inerse puan kaybolmaz, ödül iki kez verilmez.
        if (userRepository.markReferralRewarded(passenger.getId()) == 0) {
            return;
        }
        userRepository.addBonusPoints(Math.min(passenger.getId(), inviter.getId()), REWARD_POINTS);
        userRepository.addBonusPoints(Math.max(passenger.getId(), inviter.getId()), REWARD_POINTS);
        LOGGER.info("Referral reward: inviter {} and invitee {} got {} points", inviter.getId(), passenger.getId(), REWARD_POINTS);
    }

    private String ensureCode(User user) {
        if (user.getInviteCode() != null) {
            return user.getInviteCode();
        }
        for (int attempt = 0; attempt < 10; attempt++) {
            StringBuilder code = new StringBuilder();
            for (int i = 0; i < 8; i++) {
                code.append(ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length())));
            }
            Optional<User> taken = userRepository.findByInviteCode(code.toString());
            if (taken.isEmpty()) {
                user.setInviteCode(code.toString());
                return code.toString();
            }
        }
        throw new IllegalStateException("Could not generate a unique invite code");
    }
}
