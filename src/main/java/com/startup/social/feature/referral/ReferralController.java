package com.startup.social.feature.referral;

import com.startup.social.account.Accounts;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Özellik: referral. */
@RestController
public class ReferralController {

    private final ReferralService referralService;
    private final Accounts accounts;

    public ReferralController(ReferralService referralService, Accounts accounts) {
        this.referralService = referralService;
        this.accounts = accounts;
    }

    @GetMapping("/api/referrals/me")
    public ResponseEntity<ReferralService.ReferralSummary> me() {
        return ResponseEntity.ok(referralService.summary(accounts.current()));
    }
}
