package com.startup.social.controller;

import com.startup.social.exception.ConflictException;

import com.startup.social.dto.AuthLoginRequestDTO;
import com.startup.social.dto.AuthRegisterRequestDTO;
import com.startup.social.entity.CompanyMembership;
import com.startup.social.entity.ContextType;
import com.startup.social.entity.User;
import com.startup.social.repository.CompanyMembershipRepository;
import com.startup.social.repository.CompanyRepository;
import com.startup.social.repository.UserRepository;
import com.startup.social.security.ClientIpResolver;
import com.startup.social.security.JwtUtil;
import com.startup.social.security.LoginRateLimiter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.util.Locale;
import java.util.Map;
import java.util.Optional;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final UserRepository userRepository;
    private final CompanyRepository companyRepository;
    private final CompanyMembershipRepository companyMembershipRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtUtil jwtUtil;
    private final LoginRateLimiter loginRateLimiter;
    private final ClientIpResolver clientIpResolver;
    private final int ipMaxFailures;
    private final int pairMaxFailures;

    public AuthController(UserRepository userRepository,
                          PasswordEncoder passwordEncoder,
                          JwtUtil jwtUtil,
                          CompanyRepository companyRepository,
                          CompanyMembershipRepository companyMembershipRepository,
                          LoginRateLimiter loginRateLimiter,
                          ClientIpResolver clientIpResolver,
                          @Value("${app.security.login.ip-max-failures:50}") int ipMaxFailures,
                          @Value("${app.security.login.pair-max-failures:10}") int pairMaxFailures) {
        this.ipMaxFailures = Math.max(1, ipMaxFailures);
        this.pairMaxFailures = Math.max(1, pairMaxFailures);
        this.companyRepository = companyRepository;
        this.companyMembershipRepository = companyMembershipRepository;
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtUtil = jwtUtil;
        this.loginRateLimiter = loginRateLimiter;
        this.clientIpResolver = clientIpResolver;
    }

    private com.startup.social.feature.referral.ReferralService referralService;
    private com.startup.social.feature.privacy.PrivacyService privacyService;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    void setPrivacyService(com.startup.social.feature.privacy.PrivacyService privacyService) {
        this.privacyService = privacyService;
    }

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    void setReferralService(com.startup.social.feature.referral.ReferralService referralService) {
        this.referralService = referralService;
    }

    @PostMapping("/register")
    public ResponseEntity<?> register(@RequestBody @Valid AuthRegisterRequestDTO request) {
        if (privacyService != null && !Boolean.TRUE.equals(request.getAcceptTerms())) {
            throw new com.startup.social.exception.BadRequestException("TERMS_REQUIRED",
                    "Kullanım koşullarını ve aydınlatma metnini kabul etmelisin");
        }
        String email = normalizeEmail(request.getEmail());
        if (userRepository.findByEmail(email).isPresent()) {
            throw new ConflictException("EMAIL_IN_USE", "Email already in use");
        }
        User user = new User();
        user.setFullName(request.getFullName().trim());
        user.setPhone(request.getPhone().trim());
        user.setEmail(email);
        user.setPassword(passwordEncoder.encode(request.getPassword()));
        user.setRole("USER");
        user.setActiveContext(ContextType.INDIVIDUAL);
        User savedUser = userRepository.save(user);
        if (referralService != null) {
            referralService.attachInviter(savedUser, request.getInviteCode());
        }
        if (privacyService != null) {
            privacyService.recordConsent(savedUser, Boolean.TRUE.equals(request.getAcceptLocation()));
        }

        companyRepository.findByCode("ORNEKSIRKET").ifPresent(company -> {
            if (companyMembershipRepository.findFirstByUserIdAndActiveTrue(savedUser.getId()).isEmpty()) {
                CompanyMembership membership = new CompanyMembership();
                membership.setUser(savedUser);
                membership.setCompany(company);
                membership.setDepartment("Genel");
                membership.setEmployeeTitle("Calisan");
                membership.setActive(true);
                companyMembershipRepository.save(membership);
            }
        });

        return ResponseEntity.ok("User registered successfully");
    }

    @PostMapping("/login")
    public ResponseEntity<?> login(@RequestBody @Valid AuthLoginRequestDTO request,
                                   HttpServletRequest httpRequest) {
        String email = normalizeEmail(request.getEmail());
        String clientIp = clientIpResolver.resolve(httpRequest);
        String ipKey = "ip:" + clientIp;
        String pairKey = "pair:" + clientIp + "|" + email;

        // Kaba-kuvvet korumasi saldirganin kendisine uygulanir, hesaba degil:
        //  - IP basina genis sinir (password spraying),
        //  - IP + e-posta cifti basina dar sinir.
        // Hesap basina kilit YOK: aksi halde biri kurbanin e-postasiyla bilerek yanlis deneyip
        // kurbani kendi hesabindan kilitleyebilirdi.
        if (loginRateLimiter.isBlocked(ipKey, ipMaxFailures) || loginRateLimiter.isBlocked(pairKey, pairMaxFailures)) {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                    .body(Map.of("message", "Cok fazla basarisiz deneme. Lutfen biraz sonra tekrar deneyin."));
        }

        Optional<User> userOpt = userRepository.findByEmail(email);

        // Kullanici yok VEYA sifre yanlis ayni yanit: e-postanin kayitli olup olmadigini sizdirmayiz.
        if (userOpt.isEmpty() || !passwordEncoder.matches(request.getPassword(), userOpt.get().getPassword())) {
            loginRateLimiter.recordFailure(ipKey);
            loginRateLimiter.recordFailure(pairKey);
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("message", "E-posta veya sifre hatali."));
        }

        // Yalnizca ciftin sayaci sifirlanir. IP sayaci SIFIRLANMAZ: tek gecerli hesabi olan saldirgan
        // arada kendi hesabina girerek IP sinirini atlatamasin.
        loginRateLimiter.reset(pairKey);
        String token = jwtUtil.generateToken(userOpt.get().getEmail());
        return ResponseEntity.ok(Map.of("token", token));
    }

    private static String normalizeEmail(String email) {
        return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
    }
}
