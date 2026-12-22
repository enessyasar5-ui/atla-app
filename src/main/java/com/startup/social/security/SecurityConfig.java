package com.startup.social.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import com.startup.social.exception.GlobalExceptionHandler;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    private final JwtFilter jwtFilter;
    private final CustomUserDetailsService customUserDetailsService;
    private final String allowedOrigins;

    public SecurityConfig(JwtFilter jwtFilter,
                          CustomUserDetailsService customUserDetailsService,
                          @Value("${app.cors.allowed-origins}") String allowedOrigins) {
        this.jwtFilter = jwtFilter;
        this.customUserDetailsService = customUserDetailsService;
        this.allowedOrigins = allowedOrigins;
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))
                .csrf(csrf -> csrf.disable())
                .sessionManagement(session ->
                        session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        // Herkese acik: giris/kayit, odeme saglayici webhook'u, websocket el sikisma
                        .requestMatchers("/api/auth/**").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/features").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/client-errors").permitAll()
                        // Yolculuk izleme linki: tahmin edilemez, süreli token (özellik: trip-safety)
                        .requestMatchers(HttpMethod.GET, "/api/public/trip-share/*").permitAll()
                        .requestMatchers("/api/payments/webhooks/**").permitAll()
                        .requestMatchers("/ws/**").permitAll()
                        // Spring'in hata sayfasi: kapaliyken gercek 500'ler 403 gibi gorunuyordu
                        .requestMatchers("/error").permitAll()
                        // Tarayicinin CSP ihlal raporlari (kimliksiz gelir; uc kendi icinde sinirli)
                        .requestMatchers(HttpMethod.POST, "/api/security/csp-report").permitAll()
                        // Yonetici islemleri: surucu basvuru onayi + katalog (etkinlik/mekan) olusturma.
                        // Bu uclar eskiden herhangi bir girisli kullaniciya acikti; artik ROLE_ADMIN gerektiriyor.
                        .requestMatchers(HttpMethod.PATCH, "/api/drivers/applications/*/status").hasRole("ADMIN")
                        .requestMatchers("/api/admin/**").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.POST, "/api/events").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.POST, "/api/venues").hasRole("ADMIN")
                        // API semasi (springdoc) artik herkese acik degil, kimlik ister
                        .anyRequest().authenticated()
                )
                // API yanitlari JSON: hicbir sey yuklemesine/gomulmesine gerek yok.
                // (nosniff, X-Frame-Options DENY ve no-store zaten Spring Security varsayilani.)
                .headers(headers -> headers
                        .contentSecurityPolicy(csp -> csp.policyDirectives("default-src 'none'; frame-ancestors 'none'"))
                        .referrerPolicy(ref -> ref.policy(
                                org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy.NO_REFERRER)))
                // Kimlik yok/gecersiz -> 401, kimlik var yetki yok -> 403 (ikisi de tek tip JSON)
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint((request, response, e) ->
                                writeError(response, HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Oturum gerekli"))
                        .accessDeniedHandler((request, response, e) ->
                                writeError(response, HttpStatus.FORBIDDEN, "FORBIDDEN", "Bu islem icin yetkiniz yok")))
                .userDetailsService(customUserDetailsService)
                .addFilterBefore(jwtFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOriginPatterns(Arrays.stream(allowedOrigins.split(","))
                .map(String::trim)
                .filter(origin -> !origin.isEmpty())
                .collect(Collectors.toList()));
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("*"));
        config.setAllowCredentials(true);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    private static final ObjectMapper ERROR_JSON = JsonMapper.builder().build(); // tarihler ISO metni (Jackson 3 varsayılanı)

    private static void writeError(HttpServletResponse response, HttpStatus status, String code, String message)
            throws java.io.IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        ERROR_JSON.writeValue(response.getOutputStream(), GlobalExceptionHandler.body(status, code, message));
    }
}
