package com.startup.social.account;

import com.startup.social.dto.AuthLoginRequestDTO;
import com.startup.social.dto.AuthRegisterRequestDTO;
import com.startup.social.security.ClientIpResolver;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/auth")
class SignInController {

    private final SignIn signIn;
    private final ClientIpResolver clientIp;

    SignInController(SignIn signIn, ClientIpResolver clientIp) {
        this.signIn = signIn;
        this.clientIp = clientIp;
    }

    @PostMapping("/register")
    public String register(@RequestBody @Valid AuthRegisterRequestDTO request) {
        signIn.register(request);
        return "User registered successfully";
    }

    @PostMapping("/login")
    public Map<String, String> login(@RequestBody @Valid AuthLoginRequestDTO request, HttpServletRequest http) {
        return Map.of("token", signIn.login(request.getEmail(), request.getPassword(), clientIp.resolve(http)));
    }
}
