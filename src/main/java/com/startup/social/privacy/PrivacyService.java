package com.startup.social.privacy;

import com.startup.social.account.Accounts;
import com.startup.social.account.PersonalData;
import com.startup.social.account.SignUpStep;
import com.startup.social.dto.AuthRegisterRequestDTO;
import com.startup.social.entity.User;
import com.startup.social.exception.BadRequestException;
import com.startup.social.feature.safety.TripShareLinkRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
class PrivacyService implements Privacy, SignUpStep {

    private static final String LEGAL_VERSION = "2026-11-30-taslak";
    private static final int DELETION_GRACE_DAYS = 30;
    private static final int SHARE_LINK_RETENTION_DAYS = 7;
    private static final Logger LOGGER = LoggerFactory.getLogger(PrivacyService.class);

    private final Accounts accounts;
    private final List<PersonalData> modules;
    private final TripShareLinkRepository shareLinks;
    private final TransactionTemplate transaction;

    PrivacyService(Accounts accounts, List<PersonalData> modules, TripShareLinkRepository shareLinks, PlatformTransactionManager transactions) {
        this.accounts = accounts;
        this.modules = modules;
        this.shareLinks = shareLinks;
        this.transaction = new TransactionTemplate(transactions);
    }

    @Override
    public void check(AuthRegisterRequestDTO request) {
        if (!Boolean.TRUE.equals(request.getAcceptTerms())) {
            throw new BadRequestException("TERMS_REQUIRED", "Kullanım koşullarını ve aydınlatma metnini kabul etmelisin");
        }
    }

    @Override
    public void signedUp(User user, AuthRegisterRequestDTO request) {
        recordConsent(user, Boolean.TRUE.equals(request.getAcceptLocation()));
    }

    @Override
    @Transactional
    public Map<String, Object> acceptTerms(User user, boolean locationConsent) {
        User locked = accounts.lock(user.getId());
        recordConsent(locked, locationConsent);
        return status(locked);
    }

    @Override
    @Transactional
    public Map<String, Object> updateLocationConsent(User user, boolean consent) {
        User locked = accounts.lock(user.getId());
        locked.setLocationConsentAt(consent ? LocalDateTime.now() : null);
        return status(locked);
    }

    @Override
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

    @Override
    @Transactional(readOnly = true)
    public Map<String, Object> export(User user) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("exportedAt", LocalDateTime.now());
        data.put("consents", status(user));
        for (PersonalData module : modules) {
            Object part = module.export(user.getId());
            if (part != null) {
                data.put(module.name(), part);
            }
        }
        return data;
    }

    @Override
    @Transactional
    public Map<String, Object> requestDeletion(User user) {
        User locked = accounts.lock(user.getId());
        if (locked.getDeletionRequestedAt() == null) {
            locked.setDeletionRequestedAt(LocalDateTime.now());
        }
        return status(locked);
    }

    @Override
    @Transactional
    public Map<String, Object> cancelDeletion(User user) {
        User locked = accounts.lock(user.getId());
        locked.setDeletionRequestedAt(null);
        return status(locked);
    }

    @Override
    @Scheduled(cron = "0 15 3 * * *", zone = "Europe/Istanbul")
    public void nightlyCleanup() {
        LocalDateTime cutoff = LocalDateTime.now().minusDays(DELETION_GRACE_DAYS);
        int deleted = 0;
        for (Long userId : accounts.askedForDeletionBefore(cutoff)) {
            // Her kişi kendi işleminde: birinin hatası diğerlerinin silinmesini durdurmaz, o kişi ertesi gece yeniden denenir.
            try {
                deleted += Boolean.TRUE.equals(transaction.execute(status -> forget(userId, cutoff))) ? 1 : 0;
            } catch (RuntimeException exception) {
                LOGGER.error("Account {} could not be deleted: {}", userId, exception.getClass().getSimpleName());
            }
        }
        long links = shareLinks.deleteByCreatedAtBefore(LocalDateTime.now().minusDays(SHARE_LINK_RETENTION_DAYS));
        if (deleted > 0 || links > 0) {
            LOGGER.info("Privacy cleanup: {} accounts anonymized, {} share links deleted", deleted, links);
        }
    }

    private boolean forget(Long userId, LocalDateTime cutoff) {
        User user = accounts.lock(userId);
        if (user.getDeletionRequestedAt() == null || !user.getDeletionRequestedAt().isBefore(cutoff)) {
            return false; // son anda vazgeçti
        }
        modules.forEach(module -> module.forget(userId));
        return true;
    }

    private static void recordConsent(User user, boolean locationConsent) {
        user.setTermsAcceptedVersion(LEGAL_VERSION);
        user.setTermsAcceptedAt(LocalDateTime.now());
        user.setLocationConsentAt(locationConsent ? LocalDateTime.now() : null);
    }
}
