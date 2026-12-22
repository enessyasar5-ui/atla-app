package com.startup.social.account;

import com.startup.social.dto.AuthRegisterRequestDTO;
import com.startup.social.entity.ContextType;
import com.startup.social.entity.User;
import com.startup.social.exception.ApiException;
import com.startup.social.exception.BadRequestException;
import com.startup.social.exception.ConflictException;
import com.startup.social.exception.UnauthorizedException;
import com.startup.social.repository.UserRepository;
import com.startup.social.security.JwtUtil;
import com.startup.social.security.LoginRateLimiter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

@Service
class SignInService implements SignIn {

    /** bcrypt daha uzununu okumaz. */
    private static final int MAX_PASSWORD_BYTES = 72;

    private final UserRepository users;
    private final PasswordEncoder passwords;
    private final JwtUtil tokens;
    private final LoginRateLimiter limiter;
    private final List<SignUpStep> steps;
    private final int maxFailuresPerIp;
    private final int maxFailuresPerPair;
    private final String nobodysPassword;

    SignInService(UserRepository users, PasswordEncoder passwords, JwtUtil tokens, LoginRateLimiter limiter, List<SignUpStep> steps,
                  @Value("${app.security.login.ip-max-failures:50}") int maxFailuresPerIp,
                  @Value("${app.security.login.pair-max-failures:10}") int maxFailuresPerPair) {
        this.users = users;
        this.passwords = passwords;
        this.tokens = tokens;
        this.limiter = limiter;
        this.steps = steps;
        this.maxFailuresPerIp = Math.max(1, maxFailuresPerIp);
        this.maxFailuresPerPair = Math.max(1, maxFailuresPerPair);
        this.nobodysPassword = passwords.encode(UUID.randomUUID().toString());
    }

    @Override
    @Transactional
    public void register(AuthRegisterRequestDTO request) {
        steps.forEach(step -> step.check(request));
        if (tooLong(request.getPassword())) {
            throw new BadRequestException("PASSWORD_TOO_LONG", "Şifre çok uzun: en fazla 72 karakter, Türkçe harfler iki sayılır");
        }
        String email = normalize(request.getEmail());
        if (users.findByEmail(email).isPresent()) {
            throw emailInUse();
        }
        User user = new User();
        user.setFullName(request.getFullName().trim());
        user.setPhone(request.getPhone().trim());
        user.setEmail(email);
        user.setPassword(passwords.encode(request.getPassword()));
        // Herkes bireysel ve yetkisiz başlar; şirkete yalnızca davet koduyla girilir.
        user.setRole("USER");
        user.setActiveContext(ContextType.INDIVIDUAL);
        try {
            users.saveAndFlush(user);
        } catch (DataIntegrityViolationException sameEmailAtTheSameMoment) {
            throw emailInUse();
        }
        steps.forEach(step -> step.signedUp(user, request));
    }

    /**
     * Sınır saldırgana uygulanır, hesaba değil: IP başına geniş, IP + e-posta çifti başına dar. Hesap başına kilit
     * bilerek yok; yoksa biri kurbanın e-postasıyla yanlış deneyip onu kendi hesabından kilitleyebilirdi.
     * Deneme, parola denetlenmeden ÖNCE sayılır: aynı anda gelen istekler sınırı aşamaz.
     */
    @Override
    public String login(String rawEmail, String password, String clientIp) {
        String email = normalize(rawEmail);
        String ip = "ip:" + clientIp;
        String pair = "pair:" + clientIp + "|" + email;
        if (!limiter.tryAcquire(ip, maxFailuresPerIp)) {
            throw tooManyAttempts();
        }
        if (!limiter.tryAcquire(pair, maxFailuresPerPair)) {
            limiter.release(ip);
            throw tooManyAttempts();
        }

        // Kişi yoksa da bir parola denetlenir: yanıtın süresi, e-postanın kayıtlı olduğunu ele vermesin.
        Optional<User> user = users.findByEmail(email);
        boolean matches = passwords.matches(tooLong(password) ? "" : password, user.map(User::getPassword).orElse(nobodysPassword));
        if (user.isEmpty() || !matches) {
            throw new UnauthorizedException("E-posta veya şifre hatalı.");
        }

        limiter.reset(pair);
        // IP sayacı sıfırlanmaz, yalnızca bu deneme geri alınır: arada kendi hesabına giren saldırgan sınırı aşamasın.
        limiter.release(ip);
        return tokens.generateToken(user.get().getEmail());
    }

    private static boolean tooLong(String password) {
        return password.getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD_BYTES;
    }

    private static String normalize(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private static ConflictException emailInUse() {
        return new ConflictException("EMAIL_IN_USE", "Email already in use");
    }

    private static ApiException tooManyAttempts() {
        return new ApiException(HttpStatus.TOO_MANY_REQUESTS, "TOO_MANY_ATTEMPTS", "Çok fazla başarısız deneme. Biraz sonra tekrar dene.");
    }
}
