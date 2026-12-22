package com.startup.social.company;

import com.startup.social.audit.Decisions;
import com.startup.social.notice.Notices;
import com.startup.social.config.FeatureFlags;
import com.startup.social.entity.Company;
import com.startup.social.entity.CompanyMembership;
import com.startup.social.entity.ContextType;
import com.startup.social.entity.User;
import com.startup.social.exception.ApiException;
import com.startup.social.exception.BadRequestException;
import com.startup.social.exception.ConflictException;
import com.startup.social.exception.NotFoundException;
import com.startup.social.repository.CompanyMembershipRepository;
import com.startup.social.repository.CompanyRepository;
import com.startup.social.repository.UserRepository;
import com.startup.social.security.LoginRateLimiter;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
class CompanyService implements Companies {

    static final String FEATURE = "company-invite";
    private static final int MAX_WRONG_CODES = 10;
    private static final int DEFAULT_USES = 20;
    private static final int MAX_USES = 500;
    private static final int DEFAULT_DAYS = 14;
    private static final int MAX_DAYS = 90;
    /** Elle yazılacak: birbirine benzeyen 0/O ve 1/I/L yok. */
    private static final String CODE_LETTERS = "ABCDEFGHJKMNPQRSTUVWXYZ23456789";
    private static final int CODE_LENGTH = 8;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final CompanyRepository companies;
    private final CompanyInviteRepository invites;
    private final CompanyMembershipRepository memberships;
    private final UserRepository users;
    private final LoginRateLimiter limiter;
    private final FeatureFlags features;
    private final Decisions decisions;
    private final Notices notices;

    CompanyService(CompanyRepository companies, CompanyInviteRepository invites, CompanyMembershipRepository memberships,
                   UserRepository users, LoginRateLimiter limiter, FeatureFlags features,
                   Decisions decisions, Notices notices) {
        this.companies = companies;
        this.invites = invites;
        this.memberships = memberships;
        this.users = users;
        this.limiter = limiter;
        this.features = features;
        this.decisions = decisions;
        this.notices = notices;
    }

    @Override
    @Transactional
    public CompanyView join(User user, String rawCode) {
        features.require(FEATURE);
        String attempts = "company-join:" + user.getId();
        if (limiter.isBlocked(attempts, MAX_WRONG_CODES)) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "TOO_MANY_ATTEMPTS", "Çok fazla deneme. Biraz sonra tekrar dene.");
        }
        // Önce kişi kilitlenir: aynı kişi iki farklı kodla aynı anda iki şirkete giremez.
        users.findByIdForUpdate(user.getId()).orElseThrow(() -> new NotFoundException("User not found"));
        if (memberships.existsByUserIdAndActiveTrue(user.getId())) {
            throw new ConflictException("ALREADY_MEMBER", "Zaten bir şirketin üyesisin");
        }
        String code = rawCode == null ? "" : rawCode.replaceAll("[\\s-]", "").toUpperCase(Locale.ROOT);
        CompanyInvite invite = invites.findByCodeForUpdate(code)
                .filter(found -> found.usable(LocalDateTime.now()))
                .orElseThrow(() -> {
                    limiter.recordFailure(attempts);
                    // Neden bilerek söylenmez: kod deneyen biri hangi kodların var olduğunu öğrenmesin.
                    return new BadRequestException("INVITE_INVALID", "Kod geçersiz, süresi dolmuş ya da kullanım hakkı bitmiş");
                });
        invite.setUsedCount(invite.getUsedCount() + 1);

        CompanyMembership membership = new CompanyMembership();
        membership.setUser(user);
        membership.setCompany(invite.getCompany());
        membership.setActive(true);
        memberships.save(membership);
        limiter.reset(attempts);
        return view(invite.getCompany());
    }

    @Override
    @Transactional(readOnly = true)
    public List<CompanyView> list() {
        return companies.findAll(Sort.by("name")).stream().map(CompanyService::view).toList();
    }

    @Override
    @Transactional
    public CompanyView create(String name) {
        if (name == null || name.isBlank() || name.trim().length() > 120) {
            throw new BadRequestException("INVALID_NAME", "Şirket adı 1-120 karakter olmalı");
        }
        Company company = new Company();
        company.setName(name.trim());
        company.setCode(UUID.randomUUID().toString());
        Company saved = companies.save(company);
        decisions.record(Decisions.Action.COMPANY_CREATED, saved.getId(), saved.getName());
        return view(saved);
    }

    @Override
    @Transactional
    public InviteView invite(Long companyId, Integer maxUses, Integer validDays) {
        CompanyInvite invite = new CompanyInvite();
        invite.setCompany(company(companyId));
        invite.setCode(newCode());
        invite.setMaxUses(within(maxUses, DEFAULT_USES, MAX_USES, "Kullanım sayısı"));
        invite.setCreatedAt(LocalDateTime.now());
        invite.setExpiresAt(LocalDateTime.now().plusDays(within(validDays, DEFAULT_DAYS, MAX_DAYS, "Gün sayısı")));
        CompanyInvite saved = invites.save(invite);
        decisions.record(Decisions.Action.INVITE_CREATED, saved.getId(), saved.getCompany().getName() + ", " + saved.getMaxUses() + " kişi");
        return view(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public List<InviteView> invites(Long companyId) {
        return invites.findAllByCompanyIdOrderByCreatedAtDesc(company(companyId).getId()).stream().map(CompanyService::view).toList();
    }

    @Override
    @Transactional
    public InviteView revoke(Long inviteId) {
        CompanyInvite invite = invites.findByIdForUpdate(inviteId).orElseThrow(() -> new NotFoundException("Invite not found"));
        if (invite.getRevokedAt() == null) {
            invite.setRevokedAt(LocalDateTime.now());
            decisions.record(Decisions.Action.INVITE_REVOKED, invite.getId(), invite.getCompany().getName());
        }
        return view(invite);
    }

    @Override
    @Transactional(readOnly = true)
    public List<MemberView> members(Long companyId) {
        return memberships.findAllByCompanyIdAndActiveTrue(company(companyId).getId()).stream()
                .map(membership -> new MemberView(membership.getUser().getId(), membership.getUser().getFullName()))
                .toList();
    }

    @Override
    @Transactional
    public void remove(Long companyId, Long userId) {
        User user = users.findByIdForUpdate(userId).orElseThrow(() -> new NotFoundException("Member not found"));
        CompanyMembership membership = memberships.findFirstByUserIdAndActiveTrue(userId)
                .filter(found -> found.getCompany().getId().equals(companyId))
                .orElseThrow(() -> new NotFoundException("Member not found"));
        membership.setActive(false);
        user.setActiveContext(ContextType.INDIVIDUAL);
        decisions.record(Decisions.Action.MEMBER_REMOVED, userId, membership.getCompany().getName());
        notices.send(user, Notices.Kind.COMPANY_LEFT);
    }

    @Override
    @Transactional
    public void forget(Long userId) {
        memberships.findFirstByUserIdAndActiveTrue(userId).ifPresent(membership -> membership.setActive(false));
    }

    private Company company(Long id) {
        return companies.findById(id).orElseThrow(() -> new NotFoundException("Company not found"));
    }

    private static int within(Integer value, int standard, int max, String label) {
        if (value == null) {
            return standard;
        }
        if (value < 1 || value > max) {
            throw new BadRequestException("INVALID_LIMIT", label + " 1 ile " + max + " arasında olmalı");
        }
        return value;
    }

    private static String newCode() {
        StringBuilder code = new StringBuilder(CODE_LENGTH);
        for (int i = 0; i < CODE_LENGTH; i++) {
            code.append(CODE_LETTERS.charAt(RANDOM.nextInt(CODE_LETTERS.length())));
        }
        return code.toString();
    }

    private static CompanyView view(Company company) {
        return new CompanyView(company.getId(), company.getName());
    }

    private static InviteView view(CompanyInvite invite) {
        return new InviteView(invite.getId(), invite.getCode(), invite.getMaxUses(), invite.getUsedCount(),
                invite.getExpiresAt(), invite.usable(LocalDateTime.now()));
    }
}
