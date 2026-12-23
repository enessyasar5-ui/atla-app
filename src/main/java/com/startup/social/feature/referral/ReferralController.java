package com.startup.social.feature.referral;

import com.startup.social.account.Accounts;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Özellik: referral. */
@RestController
class ReferralController {

    private final Referrals referralService;
    private final Accounts accounts;

    ReferralController(Referrals referralService, Accounts accounts) {
        this.referralService = referralService;
        this.accounts = accounts;
    }

    @GetMapping("/api/referrals/me")
    public ResponseEntity<Referrals.ReferralSummary> me() {
        return ResponseEntity.ok(referralService.summary(accounts.current()));
    }
}
